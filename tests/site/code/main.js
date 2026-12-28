// A site whose own code starts Java, for the tests: `run` starts one and keeps what it said and when, by a name.
import { spawn } from 'child_process'
import { java } from 'orivon-jvm-wasm'

const runs = new Map()

/** `how` is "java" for the import, "spawn" for `child_process`; `jar` is a jar of the site, named so that the build ships it. */
globalThis.run = (name, how, jar, vmArgs, args) => {
  const began = performance.now()
  const state = { out: '', err: '', first: undefined, spawned: undefined, ended: undefined, code: undefined, signal: undefined, error: undefined }
  runs.set(name, state)
  const all = [...vmArgs, '-jar', jar === 'broken' ? 'nomain.jar' : 'site.jar', ...args]
  const child = how === 'java' ? java(all) : spawn('java', all)
  state.child = child
  child.once('spawn', () => { state.spawned = performance.now() - began })
  for (const [stream, key] of [[child.stdout, 'out'], [child.stderr, 'err']]) {
    stream.setEncoding('utf8').on('data', (text) => { state.first ??= performance.now() - began; state[key] += text })
  }
  child.on('error', (error) => { state.error = error.message })
  child.on('close', (code, signal) => { Object.assign(state, { code, signal, ended: performance.now() - began }) })
}
globalThis.stateOf = (name) => { const { child, ...state } = runs.get(name); return { ...state, pid: child.pid } }
globalThis.stop = (name) => runs.get(name).child.kill()
document.getElementById('ready').textContent = 'Ready'
