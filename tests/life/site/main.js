// starts Java by a name, keeps what it said and when, and tells the driver (tests/life/tab.mjs) on request.
import { spawn } from 'child_process'
import { java } from 'orivon-jvm-wasm'
import { promises as fs } from 'fs'
import http from 'http'

const runs = new Map()
const JAR = 'life.jar'
/** What is kept of a stream: a program that never stops writing must not be what fills the page. */
const KEPT = 400_000

const api = {
  run (name, main, args = [], { vm = [], how = 'java', windows = false, stdio, cwd, env } = {}) {
    const began = performance.now()
    const state = { out: '', err: '', bytes: 0, events: [], first: undefined, spawned: undefined, exited: undefined, ended: undefined, code: undefined, signal: undefined, error: undefined }
    runs.set(name, state)
    const at = () => Math.round(performance.now() - began)
    const options = { ...(stdio === undefined ? {} : { stdio }), ...(cwd === undefined ? {} : { cwd }), ...(env === undefined ? {} : { env }) }
    const all = [...vm, '-cp', JAR, main, ...args.map(String)]
    try {
      // `how: { sha256 }` runs `main`, a program of the site that is not Java: the C programs of notes/host-faults.
      const child = typeof how === 'object' ? spawn(main, args.map(String), { ...options, inPage: { sha256: how.sha256, files: [] } }) : how === 'java' ? java(all, { ...options, ...(windows ? { windows: document.getElementById('show') } : {}) }) : spawn('java', all, options)
      Object.defineProperty(state, 'child', { value: child, enumerable: false })
      child.once('spawn', () => { state.spawned = at(); state.events.push('spawn') })
      for (const [stream, key] of [[child.stdout, 'out'], [child.stderr, 'err']]) {
        stream?.setEncoding('utf8').on('data', (text) => { state.first ??= at(); state.bytes += text.length; state[key] = (state[key] + text).slice(-KEPT) })
      }
      child.on('error', (error) => { state.error = `${error.code ?? ''} ${error.message}`; state.events.push('error') })
      child.on('exit', (code, signal) => { Object.assign(state, { code, signal, exited: at() }); state.events.push('exit') })
      child.on('close', (code, signal) => { Object.assign(state, { code, signal, ended: at() }); state.events.push('close') })
    } catch (error) { state.error = `thrown: ${error.message}`; state.ended = at() }
  },
  state (name) { const state = runs.get(name); return state === undefined ? null : { ...state, pid: state.child?.pid } },
  forget (name) { runs.delete(name) },
  kill (name, signal) { return runs.get(name).child.kill(signal) },
  write (name, text) { runs.get(name).child.stdin.write(text) },
  end (name) { runs.get(name).child.stdin.end() },
  names () { return [...runs].map(([name, { ended }]) => `${name}${ended === undefined ? ' (runs)' : ''}`) },
  // The site's own files, as the page sees them.
  async ls (path) { return await fs.readdir(path) },
  async size (path) { return await fs.stat(path).then((s) => s.size, (e) => e.code) },
  async read (path) { return await fs.readFile(path, 'utf8').catch((e) => e.code) },
  async rm (path) { return await fs.rm(path, { recursive: true, force: true }).then(() => 'gone', (e) => e.message) },
  async estimate () { const { usage, quota } = await navigator.storage.estimate(); return { usage, quota } },
  request (port, method, path, body) {
    return new Promise((resolve, reject) => {
      const asked = http.request({ host: '127.0.0.1', port, method, path, agent: false }, (answer) => { let text = ''; answer.setEncoding('utf8'); answer.on('data', (chunk) => { text += chunk }); answer.on('end', () => { resolve({ status: answer.statusCode, text }) }) })
      asked.on('error', reject); asked.end(body)
    })
  },
  // Files of orivon.fs opened and closed by the page itself, for 8-handles.mjs: a call from the driver's own script is refused.
  async handles (kind, count) {
    const one = {
      'fs.stat (no handle)': async () => { await orivon.fs.stat('h') },
      'fs.open and close': async () => { await (await orivon.fs.open('h', 'r')).close() }
    }[kind]
    await orivon.fs.writeFile('h', new TextEncoder().encode('x'))
    for (let i = 0; i < count; i++) await one()
    return count
  },
  isolated () { return globalThis.crossOriginIsolated }
}
globalThis.life = api
document.getElementById('ready').textContent = 'Ready'
