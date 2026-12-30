#!/usr/bin/env node
// A built site in headless Chromium, with this computer's network and a folder of it in place of Orivon's:
//   node tab.mjs <site> <folder> [--port 17600] [--shot <file.png>]
// <site> is what orivon-sdk built, <folder> holds the site's private files and is kept between runs. The site is served as
// Orivon serves an isolated app. What the page says and its status line go to stdout as they change. With --shot, SIGUSR2
// writes a picture of the page. SIGTERM ends the tab at once, in the middle of whatever it does.
// TRACE=1 prints each call of the network and its answer. DIE_AT_WRITE=<n> ends the tab in the middle of its n-th change of
// <folder>. SHIM is a checkout of orivon-shim with its packages, PLAYWRIGHT names the playwright package.
import { createHash } from 'node:crypto'
import { createReadStream, existsSync, mkdirSync, readFileSync, statSync } from 'node:fs'
import { lookup } from 'node:dns/promises'
import disk from 'node:fs/promises'
import http from 'node:http'
import net from 'node:net'
import dgram from 'node:dgram'
import { createRequire } from 'node:module'
import { networkInterfaces, tmpdir } from 'node:os'
import { extname, join, normalize, resolve } from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { parseArgs } from 'node:util'

const { values: options, positionals } = parseArgs({ allowPositionals: true, options: { port: { type: 'string', default: '17600' }, shot: { type: 'string' } } })
const [site, folder] = positionals.map((path) => resolve(path))
const { SHIM } = process.env
if (folder === undefined || SHIM === undefined) { process.stderr.write('usage: SHIM=<orivon-shim> tab.mjs <site> <folder> [--port n] [--shot file]\n'); process.exit(64) }
mkdirSync(folder, { recursive: true })
const TRACED = process.env.TRACE === '1'
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json', '.wasm': 'application/wasm' }
const shimRequire = createRequire(join(SHIM, 'package.json'))
const esbuild = shimRequire('esbuild')
const { WebSocketServer } = shimRequire('ws')
const here = fileURLToPath(new URL('.', import.meta.url))
const say = (line) => { process.stdout.write(`${new Date().toISOString().slice(11, 19)} ${line}\n`) }

// The folder as orivon.fs: the shim's own, which answers as the browser does.
const { createRealDiskFs } = await (async () => {
  const source = join(SHIM, 'src/shim/tests/support/real-disk-fs.ts')
  const out = join(tmpdir(), `orivon-i2p-fs-${createHash('sha256').update(source).digest('hex').slice(0, 12)}.mjs`)
  await esbuild.build({ entryPoints: [source], bundle: true, platform: 'node', format: 'esm', outfile: out, logLevel: 'error', absWorkingDir: SHIM })
  return await import(pathToFileURL(out).href)
})()
const { orivon: { fs } } = await createRealDiskFs(folder)
// What the browser has beside it: a listing that says what each name is, the top folder's own, and an empty folder, dates and modes in one call.
{
  const { readdir, stat } = fs
  const named = (error) => { throw Object.assign(new Error(error.message), { name: 'OrivonError', code: { ENOENT: 'notFound', ENOTEMPTY: 'exists', ENOTDIR: 'invalid' }[error.code] ?? 'internal', platformCode: error.code }) }
  const at = (path) => { const whole = normalize(join(folder, path)); if (!`${whole}/`.startsWith(`${folder}/`)) throw Object.assign(new Error('outside'), { name: 'OrivonError', code: 'denied' }); return whole }
  Object.assign(fs, {
    readdir: async (path, opts) => opts?.kinds === true ? (await disk.readdir(at(path), { withFileTypes: true }).catch(named)).map((one) => ({ name: one.name, isFile: one.isFile(), isDirectory: one.isDirectory() })) : normalize(path) === '.' ? await disk.readdir(folder) : await readdir(path),
    stat: async (path) => { const { mode } = await disk.stat(at(path)).catch(named); return { ...(normalize(path) === '.' ? { size: 0, isFile: false, isDirectory: true, mtimeMs: 0 } : await stat(path)), mode: mode & 0o777 } },
    rmdir: async (path) => { await disk.rmdir(at(path)).catch(named) },
    utimes: async (path, { atimeMs, mtimeMs }) => { const now = await disk.stat(at(path)).catch(named); await disk.utimes(at(path), (atimeMs ?? now.atimeMs) / 1000, (mtimeMs ?? now.mtimeMs) / 1000).catch(named) },
    chmod: async (path, mode) => { await disk.chmod(at(path), mode).catch(named) }
  })
}

// DIE_AT_WRITE: the tab is gone in the middle of that change of the folder, counted from the start; of bytes that were being
// written the first half is there, and nothing asked after it is done.
const dieAt = Number(process.env.DIE_AT_WRITE ?? Infinity)
let changes = 0
let died = false
const isChange = ({ what, args }) => ['fs.writeFile', 'fs.rename', 'fs.rm', 'fs.mkdir', 'fs.rmdir', 'fs.utimes', 'fs.chmod', 'file.write', 'file.truncate'].includes(what) || (what === 'fs.open' && args[1] !== 'r' && args[1] !== 'r+')

const failed = (error) => Object.assign(new Error(error.message), {
  code: { ECONNREFUSED: 'reset', ECONNRESET: 'reset', EPIPE: 'reset', EADDRINUSE: 'limit' }[error.code] ?? (typeof error.code === 'string' && !error.code.startsWith('E') ? error.code : 'unreachable'),
  platformCode: error.platformCode ?? error.code
})
/** Resolves once `event` came, rejects with the first error. */
const until = (emitter, event) => new Promise((resolve, reject) => { emitter.once(event, resolve); emitter.once('error', reject) })

/** What one page holds, gone with it. */
class Holder {
  #handles = new Map()
  #files = new Map()
  #paths = new Map()
  #last = 0

  #hold (object) { this.#handles.set(++this.#last, object); return this.#last }
  #of (handle) { const found = this.#handles.get(handle); if (found === undefined) throw Object.assign(new Error('closed'), { code: 'closed' }); return found }

  close () {
    for (const one of this.#handles.values()) one.raw.destroy?.() ?? one.raw.close?.()
    for (const file of this.#files.values()) file.close().catch(() => {})
    this.#handles.clear()
  }

  #tcp (raw) {
    raw.on('error', (error) => { one.error = error })
    const one = { raw }
    const handle = this.#hold(one)
    return { handle, remoteAddress: raw.remoteAddress ?? '127.0.0.1', remotePort: raw.remotePort ?? 0, localAddress: raw.localAddress ?? '127.0.0.1', localPort: raw.localPort ?? 0 }
  }

  /** What an array gives one at a time: `put` from an event, `take` by the page. */
  static #queue () {
    const items = []
    let wake
    return { items, put (item) { items.push(item); wake?.() }, async wait () { if (items.length === 0) await new Promise((resolve) => { wake = resolve }); wake = undefined } }
  }

  async answer (head, bytes) {
    const { what } = head
    if (died) return await new Promise(() => {})
    if (isChange(head) && ++changes >= dieAt) {
      died = true
      if (what === 'file.write' || what === 'fs.writeFile') await this.#change(head, bytes.subarray(0, bytes.length >> 1))
      say(`gone at change ${changes}: ${what} ${JSON.stringify(head.args ?? this.#paths.get(head.file))}, ${bytes.length} bytes`)
      void end(9)
      return await new Promise(() => {})
    }
    return await this.#change(head, bytes)
  }

  async #change (head, bytes) {
    const { what } = head
    if (what === 'fs.readFile') return [null, await fs.readFile(...head.args)]
    if (what === 'fs.writeFile') return [await fs.writeFile(...head.args, bytes)]
    if (what === 'fs.open') { const file = await fs.open(...head.args); this.#files.set(++this.#last, file); this.#paths.set(this.#last, head.args[0]); return [this.#last] }
    if (what.startsWith('fs.')) return [await fs[what.slice(3)](...head.args.map((one) => one ?? undefined))]
    if (what.startsWith('file.')) {
      const file = this.#files.get(head.file)
      if (what === 'file.read') return [null, await file.read(head)]
      if (what === 'file.write') return [await file.write({ position: head.position, data: bytes })]
      if (what === 'file.truncate') return [await file.truncate(head.length)]
      if (what === 'file.close') { this.#files.delete(head.file); this.#paths.delete(head.file) }
      return [await file[what.slice(5)]()]
    }
    if (what === 'net.connect') {
      const raw = net.connect({ host: head.options.host, port: head.options.port, allowHalfOpen: true, ...(head.options.localPort === undefined ? {} : { localPort: head.options.localPort }) })
      raw.pause()
      await until(raw, 'connect')
      return [this.#tcp(raw)]
    }
    if (what === 'net.listen') {
      const waiting = Holder.#queue()
      const raw = net.createServer({ allowHalfOpen: true, pauseOnConnect: true }, (socket) => { waiting.put(socket) })
      raw.listen(head.options.port, head.options.address ?? (head.options.scope === 'network' ? '0.0.0.0' : '127.0.0.1'))
      await until(raw, 'listening')
      raw.on('close', () => { waiting.put(null) })
      say(`listens on TCP ${raw.address().address}:${raw.address().port}`)
      return [{ handle: this.#hold({ raw, waiting }), localAddress: raw.address().address, localPort: raw.address().port }]
    }
    if (what === 'net.udpBind') {
      const waiting = Holder.#queue()
      const raw = dgram.createSocket('udp4')
      raw.bind(head.options.port, head.options.address ?? (head.options.scope === 'network' ? '0.0.0.0' : '127.0.0.1'))
      await until(raw, 'listening')
      // As the browser does: past what is worth keeping, datagrams are dropped.
      raw.on('message', (data, from) => { if (waiting.items.length < 1024) waiting.put({ data, from }) })
      raw.on('error', () => {})
      raw.on('close', () => { waiting.put(null) })
      say(`listens on UDP ${raw.address().address}:${raw.address().port}`)
      return [{ handle: this.#hold({ raw, waiting }), localAddress: raw.address().address, localPort: raw.address().port }]
    }
    if (what === 'net.lookup') return [(await lookup(head.hostname, { all: true })).map(({ address, family }) => ({ address, family: family === 6 ? 'IPv6' : 'IPv4' }))]
    if (what === 'net.localAddresses') return [Object.values(networkInterfaces()).flat().filter((one) => !one.internal).map(({ address, family }) => ({ address, family }))]
    if (what === 'page.there') return [await new Promise((resolve) => { program(head.url, 'HEAD').on('response', (answer) => { answer.resume(); resolve(true) }).on('error', () => { resolve(false) }).end() })]
    if (what === 'net.close') {
      const one = this.#handles.get(head.handle)
      this.#handles.delete(head.handle)
      if (one !== undefined) one.raw.destroy === undefined ? one.raw.close() : one.raw.destroy()
      return [null]
    }
    const one = this.#of(head.handle)
    const { raw, waiting } = one
    switch (what) {
      case 'server.accept': {
        await waiting.wait()
        const socket = waiting.items.shift()
        return [socket === null ? 'end' : this.#tcp(socket)]
      }
      case 'tcp.read':
        for (;;) {
          const chunk = raw.read()
          if (chunk !== null) return [null, chunk]
          if (one.error !== undefined) throw one.error
          if (raw.readableEnded || raw.destroyed) return ['end']
          await new Promise((resolve) => {
            const done = () => { for (const name of ['readable', 'end', 'close', 'error']) raw.off(name, done); resolve() }
            for (const name of ['readable', 'end', 'close', 'error']) raw.on(name, done)
          })
        }
      case 'tcp.write': return [await new Promise((resolve, reject) => { raw.write(bytes, (error) => { error == null ? resolve(null) : reject(error) }) })]
      case 'tcp.end': return [await new Promise((resolve) => { raw.end(() => { resolve(null) }) })]
      case 'tcp.reset': raw.resetAndDestroy(); return [null]
      case 'tcp.noDelay': raw.setNoDelay(head.on); return [null]
      case 'tcp.keepAlive': raw.setKeepAlive(head.on, head.delay); return [null]
      case 'udp.read': {
        await waiting.wait()
        const some = waiting.items.splice(0, 256)
        if (some[0] === null) return ['end']
        const real = some.filter((item) => item !== null)
        if (real.length < some.length) waiting.put(null)
        return [real.map(({ data, from }) => ({ length: data.length, address: from.address, port: from.port, family: from.family })), Buffer.concat(real.map(({ data }) => data))]
      }
      case 'udp.write': return [await new Promise((resolve, reject) => { raw.send(bytes, head.port, head.address, (error) => { error == null ? resolve(null) : reject(error) }) })]
    }
    throw new Error(`nothing answers ${what}`)
  }
}

/** A request to the program's own page: `*.localhost` is this computer whatever its resolver says. */
const program = (url, method, headers = {}) => { const at = new URL(url); return http.request({ host: '127.0.0.1', port: at.port, path: `${at.pathname}${at.search}`, method, headers: { ...headers, host: at.host } }) }

const { pack, unpack } = await import(`data:text/javascript,${encodeURIComponent(/export function pack[\s\S]*?\n}\nexport function unpack[\s\S]*?\n}/.exec(readFileSync(join(here, 'page.js'), 'utf8'))[0].replace(/text\[0\]/g, 'new TextEncoder()').replace(/text\[1\]/g, 'new TextDecoder()'))}`)

const server = http.createServer((request, response) => {
  let path = normalize(decodeURIComponent(new URL(request.url, 'http://x').pathname))
  if (path === '/') path = '/index.html'
  const file = join(site, path)
  const headers = { 'Cross-Origin-Opener-Policy': 'same-origin', 'Cross-Origin-Embedder-Policy': 'require-corp' }
  if (!file.startsWith(site) || !existsSync(file) || !statSync(file).isFile()) { response.writeHead(404, headers); response.end(); return }
  response.writeHead(200, { ...headers, 'Content-Type': TYPES[extname(file)] ?? 'application/octet-stream' })
  // The SDK's page for a visitor without Orivon holds the site back; this is not Orivon, so it is left out.
  if (extname(file) === '.html') { response.end(readFileSync(file, 'utf8').replace(/<script src="orivon-gate\/[^"]*"[^>]*><\/script>/g, '')); return }
  createReadStream(file).pipe(response)
})
const bridge = new WebSocketServer({ server, maxPayload: 1 << 30, perMessageDeflate: false })
bridge.on('connection', (socket) => {
  const holder = new Holder()
  socket.on('message', (data) => {
    const [head, bytes] = unpack(data.buffer.slice(data.byteOffset, data.byteOffset + data.length))
    if (TRACED && !/^(?:fs|file)\./.test(head.what)) say(`-> ${JSON.stringify(head)} ${bytes.length} bytes`)
    holder.answer(head, bytes).then(([value, back]) => {
      if (TRACED && !/^(?:fs|file)\./.test(head.what)) say(`<- ${head.id} ${JSON.stringify(value)} ${back?.length ?? 0} bytes`)
      socket.send(pack({ id: head.id, value: value ?? null }, back)) }, (error) => {
      if (TRACED) say(`<- ${head.id} ${error.stack}`)
      const { message, code, platformCode } = error.name === 'OrivonError' ? error : failed(error)
      socket.send(pack({ id: head.id, error: { message, code, platformCode } }))
    })
  })
  socket.on('close', () => { holder.close() })
})
server.listen(Number(options.port), '127.0.0.1')
await until(server, 'listening')

const script = await esbuild.build({ entryPoints: [join(here, 'page.js')], bundle: true, write: false, format: 'iife', platform: 'browser', logLevel: 'error', define: { BRIDGE: JSON.stringify(`ws://127.0.0.1:${options.port}/`) } })
const node = await esbuild.build({
  stdin: {
    contents: `import { installGlobals, NODE_IDENTITY, VIRTUAL_ROOT, VIRTUAL_TMPDIR } from ${JSON.stringify(join(SHIM, 'src/shim/globals.ts'))}
installGlobals({ root: VIRTUAL_ROOT, tmpdir: VIRTUAL_TMPDIR, node: NODE_IDENTITY }, window)`,
    resolveDir: SHIM, loader: 'js'
  },
  bundle: true, write: false, format: 'iife', platform: 'browser', absWorkingDir: SHIM, logLevel: 'error', alias: { 'path/posix': join(SHIM, 'src/shim/polyfills/path.ts') }
})
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT ?? '/opt/node22/lib/node_modules/playwright')
// CHROMIUM_ARGS: more of the browser's own options, split at spaces, for a profile.
const browser = await chromium.launch({ channel: 'chromium', args: (process.env.CHROMIUM_ARGS ?? '').split(' ').filter(Boolean) })
const end = async (code) => { await browser.close().catch(() => {}); process.exit(code) }
for (const signal of ['SIGTERM', 'SIGINT']) process.on(signal, () => { say(`ended after ${changes} changes of the folder`); void end(0) })
const page = await browser.newPage({ viewport: { width: 1280, height: 900 } })
page.on('console', (message) => { if (message.type() !== 'debug') say(`${message.type()}: ${message.text().slice(0, 2000)}`) })
page.on('pageerror', (error) => { say(`pageerror: ${error.stack}`) })
page.on('requestfailed', (request) => { say(`no answer to ${request.url()}: ${request.failure()?.errorText}`) })
page.on('crash', () => { say('THE TAB CRASHED'); void end(1) })
// What the program serves, without the headers that refuse a frame and with those an isolated page asks of one.
await page.route(/^http:\/\/[a-z]+\.localhost:/, async (route) => {
  const asked = route.request()
  const answer = await new Promise((resolve, reject) => { const out = program(asked.url(), asked.method(), asked.headers()); out.on('response', resolve).on('error', reject); out.end(asked.postDataBuffer() ?? undefined) }).catch(() => undefined)
  if (answer === undefined) { await route.abort(); return }
  // A redirect given here is followed past this function, to the headers it takes away: the frame is sent on by its page.
  if (answer.statusCode >= 300 && answer.statusCode < 400 && answer.headers.location !== undefined && asked.resourceType() === 'document') {
    answer.resume()
    await route.fulfill({ status: 200, headers: { 'content-type': 'text/html', 'cross-origin-embedder-policy': 'require-corp', 'cross-origin-resource-policy': 'cross-origin' }, body: `<meta http-equiv="refresh" content="0;url=${new URL(answer.headers.location, asked.url()).href.replace(/"/g, '%22')}">` })
    return
  }
  const parts = []
  for await (const part of answer) parts.push(part)
  const headers = Object.fromEntries(Object.entries(answer.headers).filter(([name]) => !['x-frame-options', 'content-security-policy', 'transfer-encoding', 'content-length'].includes(name)).map(([name, text]) => [name, String(text)]))
  await route.fulfill({ status: answer.statusCode, headers: { ...headers, 'cross-origin-embedder-policy': 'require-corp', 'cross-origin-resource-policy': 'cross-origin' }, body: Buffer.concat(parts) })
})
await page.exposeFunction('i2pTabSays', (line) => { say(line) })
await page.addInitScript({ content: `if (window === window.top) {${script.outputFiles[0].text}}` })
await page.addInitScript({ content: `if (window === window.top) {${node.outputFiles[0].text}}` })
await page.addInitScript({
  content: `if (window === window.top) addEventListener('DOMContentLoaded', () => {
  const [output, status] = [document.getElementById('output'), document.getElementById('status')]
  if (output === null) return
  new MutationObserver((changes) => { for (const change of changes) for (const node of change.addedNodes) i2pTabSays('java: ' + node.textContent.trimEnd()) }).observe(output, { childList: true })
  new MutationObserver(() => { i2pTabSays('status: ' + status.textContent) }).observe(status, { childList: true })
})`
})
if (options.shot !== undefined) process.on('SIGUSR2', () => { page.screenshot({ path: options.shot }).then(() => { say(`picture in ${options.shot}`) }, (error) => { say(`no picture: ${error.message}`) }) })
await page.goto(`http://127.0.0.1:${options.port}/`)
say(`open in Chromium ${browser.version()}`)
