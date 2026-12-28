#!/usr/bin/env node
// How long a site takes from opening to the first line of its jar, in headless Chromium, first visit and later ones, and what the
// page holds meanwhile. The site is built by orivon-sdk with this repository's plugin and served as an installed site is:
// cross-origin isolated, its files cacheable.
//
//   node scripts/start/page.mjs <jar> [--dist <J3 folder>] [--visits 3] [--work <folder>] [--until <text>] [--then <text>]... [--vm <option>]...
//
// ORIVON_SDK names a checkout of orivon-sdk (with its packages installed), SHIM one of orivon-shim, PLAYWRIGHT the
// playwright package, SHOW=1 prints the program's output. --until is the text of the output that ends the measure (default "Hello"). Console lines of the
// page that begin with "@t " are printed with their time after the visit began: what an instrumented build says.
import { spawnSync } from 'node:child_process'
import { cpSync, createReadStream, existsSync, mkdirSync, readFileSync, rmSync, statSync, writeFileSync } from 'node:fs'
import { createServer } from 'node:http'
import { tmpdir } from 'node:os'
import { extname, join, normalize, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { playwright, stubScript } from '../../plugin/tests/browser.mjs'

const PLUGIN = fileURLToPath(new URL('../../plugin', import.meta.url))
const argv = process.argv.slice(2)
const options = { dist: resolve(PLUGIN, '../dist'), visits: '3', work: join(tmpdir(), 'orivon-jvm-start'), until: 'Hello', vm: [], then: [] }
let jar
for (let at = 0; at < argv.length; at++) {
  if (argv[at] === '--vm') options.vm.push(argv[++at])
  else if (argv[at] === '--then') options.then.push(argv[++at])
  else if (argv[at].startsWith('--')) options[argv[at].slice(2)] = argv[++at]
  else jar = argv[at]
}
const SDK = process.env.ORIVON_SDK
if (jar === undefined || SDK === undefined) { console.error('usage: ORIVON_SDK=<sdk> page.mjs <jar> [--dist <folder>]'); process.exit(64) }

const project = join(options.work, 'project')
rmSync(project, { recursive: true, force: true })
mkdirSync(join(project, 'node_modules/orivon-jvm-wasm'), { recursive: true })
for (const name of ['index.js', 'settings.js', 'dist.js', 'jars.js', 'zip.js', 'modules.js', 'findings.js', 'package.json', 'runtime', 'pages']) cpSync(join(PLUGIN, name), join(project, 'node_modules/orivon-jvm-wasm', name), { recursive: true })
writeFileSync(join(project, 'package.json'), JSON.stringify({ name: 'start', version: '1.0.0', devDependencies: { 'orivon-jvm-wasm': '*' }, 'orivon-jvm': { jar: 'app.jar', vmArgs: options.vm } }))
cpSync(resolve(jar), join(project, 'app.jar'))
const made = spawnSync(process.execPath, [join(SDK, 'packages/sdk/bin/orivon-sdk.js'), 'build'], { cwd: project, encoding: 'utf8', env: { ...process.env, ORIVON_JVM_DIST: resolve(options.dist), ORIVON_SHIM_ROOT: process.env.SHIM } })
if (made.status !== 0) { console.error(made.stdout, made.stderr); process.exit(1) }

const root = join(project, 'dist')
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json', '.wasm': 'application/wasm' }
const served = []
const server = createServer((request, response) => {
  let path = normalize(decodeURIComponent(new URL(request.url, 'http://x').pathname))
  if (path === '/') path = '/index.html'
  const file = join(root, path)
  const headers = { 'Cross-Origin-Opener-Policy': 'same-origin', 'Cross-Origin-Embedder-Policy': 'require-corp' }
  if (!file.startsWith(root) || !existsSync(file) || !statSync(file).isFile()) { response.writeHead(404, headers); response.end(); return }
  served.push(path)
  if (extname(file) === '.html') { response.writeHead(200, { ...headers, 'Content-Type': 'text/html' }); response.end(readFileSync(file, 'utf8').replace(/<script src="orivon-gate\/[^"]*"[^>]*><\/script>/g, '')); return }
  response.writeHead(200, { ...headers, 'Content-Type': TYPES[extname(file)] ?? 'application/octet-stream', 'Content-Length': statSync(file).size, 'Cache-Control': 'max-age=31536000, immutable' })
  createReadStream(file).pipe(response)
})
await new Promise((done) => server.listen(0, '127.0.0.1', done))

/** Resident and private memory of the browser's processes, in MB. */
function memory (pid) {
  const kids = new Map()
  for (const line of spawnSync('ps', ['-eo', 'pid=,ppid='], { encoding: 'utf8' }).stdout.trim().split('\n')) {
    const [child, parent] = line.trim().split(/\s+/).map(Number)
    kids.set(parent, [...(kids.get(parent) ?? []), child])
  }
  const all = []
  const walk = (one) => { all.push(one); for (const child of kids.get(one) ?? []) walk(child) }
  walk(pid)
  let kb = 0
  for (const one of all) {
    try { kb += Number(/^Pss:\s+(\d+)/m.exec(readFileSync(`/proc/${String(one)}/smaps_rollup`, 'utf8'))?.[1] ?? 0) } catch {}
  }
  return Math.round(kb / 1024)
}

const profile = join(options.work, 'profile')
rmSync(profile, { recursive: true, force: true })
const context = await playwright().chromium.launchPersistentContext(profile, { channel: 'chromium', headless: true })
await context.addInitScript({ content: await stubScript() })
if (process.env.AHEAD === '1') await context.addInitScript(() => localStorage.setItem('ahead', '1'))
const browserPid = Number(spawnSync('pgrep', ['-o', '-f', profile], { encoding: 'utf8' }).stdout.trim())
for (let visit = 1; visit <= Number(options.visits); visit++) {
  const page = await context.newPage()
  const said = []
  let began = 0
  page.on('console', (message) => { if (message.text().startsWith('@t ')) said.push(message.text().slice(3)); else if (message.type() === 'error' || message.type() === 'warning') said.push(`${message.type()}: ${message.text()}`) })
  page.on('pageerror', (error) => said.push(`pageerror: ${error.message}`))
  const before = memory(browserPid)
  served.length = 0
  began = Date.now()
  await page.goto(`http://127.0.0.1:${String(server.address().port)}/`)
  await page.waitForFunction((text) => document.getElementById('output').textContent.includes(text) || document.getElementById('status').className === 'failed', options.until, { timeout: 180_000, polling: 'raf' })
  const took = Date.now() - began
  const held = memory(browserPid)
  const times = await page.evaluate(() => ({
    status: document.getElementById('status').className === 'failed' ? document.getElementById('status').textContent : '',
    origin: performance.timeOrigin,
    fetched: performance.getEntriesByType('resource').filter((one) => one.duration > 20).map((one) => `${one.name.replace(location.origin, '')} ${Math.round(one.startTime)}..${Math.round(one.responseEnd)}`)
  }))
  console.log(`visit ${String(visit)}: ${String(took)} ms to "${options.until}"; browser ${String(before)} -> ${String(held)} MB (PSS); ${String(served.length)} requests reached the server`)
  if (process.env.SHOW !== undefined) console.log(await page.evaluate(() => document.getElementById('output').textContent))
  if (times.status !== '') { console.log(times.status); process.exitCode = 1 }
  for (const text of options.then) {
    await page.waitForFunction((t) => document.getElementById('output').textContent.includes(t) || document.getElementById('status').className === 'failed', text, { timeout: 180_000 })
    await new Promise((done) => setTimeout(done, 1500))
    console.log(`  at "${text}": ${String(memory(browserPid))} MB (PSS)`)
  }
  for (const line of times.fetched) console.log(`  fetched ${line}`)
  for (const line of said) console.log(`  ${line.replace(/^(\d{13}(\.\d+)?)/, (at) => `+${String(Math.round(Number(at) - times.origin))}`)}`)
  await new Promise((done) => setTimeout(done, Number(process.env.LINGER ?? 1000)))
  await page.close()
  await new Promise((done) => setTimeout(done, Number(process.env.LINGER ?? 1000)))
}
await context.close()
server.close()
server.closeAllConnections()
