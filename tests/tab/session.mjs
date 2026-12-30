// How a program gets a run in a tab: the files it is given, the server that keeps the tabs (started where none runs), and the run.
import { createHash } from 'node:crypto'
import { execFileSync, spawn } from 'node:child_process'
import { chownSync, closeSync, existsSync, lstatSync, mkdirSync, openSync, readFileSync, readdirSync, readlinkSync, rmSync, statSync } from 'node:fs'
import { connect } from 'node:net'
import { tmpdir } from 'node:os'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { lines, send } from './wire.mjs'

const HERE = dirname(fileURLToPath(import.meta.url))
export const HOME = '/usr/lib/jvm/orivon'
export const windows = process.platform === 'win32'
export const fail = (why, status = 125) => { process.stderr.write(`[tab] ${why}\n`); process.exit(status) }
const ORIVON = process.env.ORIVON ?? fail('ORIVON: the checkout of the browser, built for its end-to-end tests')

// ---- The server

const user = process.getuid?.() === 0 ? process.env.TAB_USER ?? 'orv' : undefined
/** One for each version of these files, so that two checkouts that differ do not share a server. */
const version = createHash('sha256').update(ORIVON)
for (const name of ['orivon.mjs', 'page.js', 'serve.mjs', 'session.mjs', 'wire.mjs']) version.update(readFileSync(join(HERE, name)))
export const state = process.env.TAB_STATE ?? join(windows ? tmpdir() : '/tmp', `orivon-tab-${process.getuid?.() ?? 'own'}-${version.digest('hex').slice(0, 10)}`)
export const address = join(state, 'server.json')

export const pause = (ms) => new Promise((resolve) => { setTimeout(resolve, ms) })
const reach = (port) => new Promise((resolve) => {
  const socket = connect({ host: '127.0.0.1', port }, () => { socket.setNoDelay(true); resolve(socket) })
  socket.on('error', () => { resolve(undefined) })
})
async function reached () {
  let text
  try { text = JSON.parse(readFileSync(address, 'utf8')) } catch { return undefined }
  const socket = await reach(text.port)
  if (socket === undefined) rmSync(address, { force: true })
  return socket === undefined ? undefined : { socket, token: text.token }
}

function start () {
  mkdirSync(state, { recursive: true, mode: 0o755 })
  const log = openSync(join(state, 'serve.log'), 'a')
  const settings = Object.fromEntries(Object.entries(process.env).filter(([name]) => name.startsWith('TAB_') || name.startsWith('ORIVON_ALLOW')))
  let words = [process.execPath, join(ORIVON, 'scripts/run/run-headless.mjs'), process.execPath, join(HERE, 'serve.mjs'), state]
  let env = { ...process.env, ORIVON, ORIVON_WINDOW_NO_FOCUS: '1' }
  if (user !== undefined) {
    // Electron does not run as root.
    const id = (flag) => Number(execFileSync('id', [flag, user], { encoding: 'utf8' }))
    chownSync(state, id('-u'), id('-g'))
    const kept = { HOME: `/home/${user}`, USER: user, LANG: 'C.UTF-8', PATH: process.env.PATH, CI: 'true', ORIVON, ...settings }
    words = ['runuser', '-u', user, '--', 'env', '-i', ...Object.entries(kept).map(([name, value]) => `${name}=${value}`), ...words]
    env = process.env
  }
  const child = spawn(words[0], words.slice(1), { detached: true, stdio: ['ignore', log, log], env, windowsHide: true, cwd: ORIVON })
  closeSync(log)
  const held = { ended: undefined }
  child.on('error', (error) => { held.ended = error.message })
  child.on('exit', (code) => { held.ended ??= `it ended with ${code}` })
  child.unref()
  return held
}

export async function serverSocket (starts) {
  const deadline = Date.now() + 240_000
  const lock = `${state}.starting`
  let mine
  // `fail` ends this process, so nothing after it would give the lock back.
  const refuse = (why) => { rmSync(lock, { recursive: true, force: true }); fail(why) }
  try {
    for (;;) {
      const found = await reached()
      if (found !== undefined) return found
      if (!starts) return undefined
      if (mine === undefined) {
        try { mkdirSync(lock); mine = start() } catch (error) {
          if (error.code !== 'EEXIST') throw error
          if (Date.now() - (statSync(lock, { throwIfNoEntry: false })?.mtimeMs ?? Date.now()) > 240_000) rmSync(lock, { recursive: true, force: true })
        }
      } else if (mine.ended !== undefined) refuse(`Orivon did not open: ${mine.ended}; ${join(state, 'serve.log')}:\n${readFileSync(join(state, 'serve.log'), 'utf8').split('\n').slice(-15).join('\n')}`)
      if (Date.now() > deadline) refuse(`Orivon did not open in 240 s: ${join(state, 'serve.log')}`)
      await pause(150)
    }
  } finally { if (mine !== undefined) rmSync(lock, { recursive: true, force: true }) }
}

// ---- What a program is given

export const below = (path, folder) => path === folder || path.startsWith(folder === '/' ? '/' : `${folder}/`)

/** The files of `<root>`: `{ files, sources }`, `sources` being where the bytes of each hash are. `site` and `only` as client.mjs says. */
export function filesOf (root, { site = [], only = [], cwd = '/' }) {
  const files = new Map()
  const sources = new Map()
  const add = (path) => {
    // The last are the host's own records of a run in Node: links and modes.
    if (below(path, HOME) || files.has(path) || path.startsWith('/.orivon-shim')) return
    const at = join(root, path)
    const about = lstatSync(at, { throwIfNoEntry: false })
    if (about === undefined) return
    const mode = windows ? 0o644 : about.mode & 0o777
    if (about.isDirectory()) {
      if (path !== '/') files.set(path, { path, type: 'dir', mode })
      for (const name of readdirSync(at)) add(path === '/' ? `/${name}` : `${path}/${name}`)
    } else if (about.isSymbolicLink()) files.set(path, { path, type: 'link', target: readlinkSync(at) })
    else if (about.isFile()) {
      const sha256 = createHash('sha256').update(readFileSync(at)).digest('hex')
      sources.set(sha256, at)
      files.set(path, { path, type: 'file', mode, sha256, ...(site.some((folder) => below(path, folder)) ? { site: true } : {}) })
    }
  }
  for (const path of only.length > 0 ? only : ['/']) add(path)
  if (only.length > 0 && cwd !== '/' && !files.has(cwd)) files.set(cwd, { path: cwd, type: 'dir', mode: 0o755 })
  return { files: [...files.values()], sources }
}

/** The Java that JAVA_WASM, JAVA_HOME_IMAGE and JSPAWNHELPER name, or that lies in `<root>`. */
export function javaPaths (root = '/') {
  const image = resolve(process.env.JAVA_HOME_IMAGE ?? join(root, HOME))
  const wasm = resolve(process.env.JAVA_WASM ?? join(root, HOME, 'bin/java'))
  const helper = [process.env.JSPAWNHELPER, join(dirname(wasm), 'jspawnhelper.wasm'), join(image, 'lib/jspawnhelper')].find((path) => path !== undefined && existsSync(path))
  return { wasm, image, ...(helper === undefined ? {} : { helper: resolve(helper) }) }
}

// ---- A run

const PART = 3 << 18

async function attempt (run, { sources, out, left, input }) {
  const { socket, token } = await serverSocket(true)
  let taken = false
  let ended
  const done = new Promise((resolve) => { socket.on('close', () => { resolve() }); socket.on('error', () => {}) })
  lines(socket, (message) => {
    if (message.need !== undefined) {
      taken = true
      void (async () => {
        for (const sha256 of message.need) {
          const bytes = readFileSync(sources.get(sha256))
          for (let at = 0, last = false; !last; at += PART) {
            last = at + PART >= bytes.length
            await send(socket, { blob: sha256, data: bytes.subarray(at, at + PART).toString('base64'), last })
          }
        }
      })()
    } else if (message.ready === true) input((data) => send(socket, { input: data === null ? null : data.toString('base64') }))
    else if (message.out !== undefined) {
      const wait = out(message.out, Buffer.from(message.data, 'base64'))
      if (wait !== undefined) { socket.pause(); void wait.then(() => { socket.resume() }) }
    } else if (message.left !== undefined || message.gone !== undefined) left(message)
    else if (message.end !== undefined) ended = message
  })
  void send(socket, { token, run })
  await done
  return { taken, ended }
}

/**
 * Runs Java in a tab. `run`: `{ files, args, cwd, env, limit, fresh, java }`. `sources` holds the bytes of each file; `out(fd, bytes)`,
 * `left(message)` and `input(give)` are its streams and what it leaves. Answers `{ end, log }`.
 */
export async function runInTab (run, streams) {
  for (let tries = 0; tries < 3; tries++) {
    const { taken, ended } = await attempt(run, streams)
    if (ended !== undefined) return ended
    if (taken) break
    // A server that was just ending took nothing: the next one is started.
    await pause(300)
  }
  return fail(`the server of the tabs went away: ${join(state, 'serve.log')}`)
}
