import { Worker, isMainThread, workerData, parentPort } from 'node:worker_threads'
import { setFlagsFromString } from 'node:v8'; import { runInThisContext } from 'node:vm'
if (isMainThread) { setFlagsFromString('--allow-natives-syntax'); for (const w of process.argv.slice(2)) await new Promise(r => new Worker(new URL(import.meta.url), { workerData: w, argv: [], resourceLimits: { stackSizeMb: 8 } }).on('message', m => console.log(w.padEnd(16), m)).on('error', e => { console.log(w, String(e)) }).on('exit', r)) }
else {
  const compiled = runInThisContext('(f) => !%IsUncompiledWasmFunction(f)')
  const bytes = new Uint8Array([0, 97, 115, 109, 1, 0, 0, 0, 1, 5, 1, 0x60, 0, 1, 0x7f, 3, 2, 1, 0, 7, 5, 1, 1, 102, 0, 0, 10, 6, 1, 4, 0, 0x41, 42, 11])
  const { f } = new WebAssembly.Instance(new WebAssembly.Module(bytes)).exports; f()
  const gone = (() => { let a = []; for (let i = 0; i < 20000; i++) a.push({ i, s: 'x' + i }); return new WeakRef(a) })()
  // old garbage too: made old by scavenges
  let old = Array.from({ length: 30000 }, (_, i) => [i]); for (let i = 0; i < 3e6; i++) ({ i }); const oldRef = new WeakRef(old); old = null
  await new Promise(r => setTimeout(r, 60))
 old = Array.from({ length: 30000 }, (_, i) => [i]); for (let i = 0; i < 6e6; i++) ({ i }); const oldRef2 = new WeakRef(old); old = null; await new Promise(r => setTimeout(r, 0))
  const M = 1 << 20; const v = workerData; const [kind, a, b] = v.split(':'); const mb = Number(a) * M
  const RAB = (n) => new ArrayBuffer(n, { maxByteLength: n })
  process._rawDebug('  begin'); const t = performance.now(); let n = 0; const held = []
  const dead = () => false
  if (kind === 'own') for (let i = 0; i < 4; i++) held.push(RAB(1 << 30))
  if (kind === 'steps') { held.push(RAB(mb)); for (; n < Number(b); n++) held.push(new ArrayBuffer(1024)) }
  if (kind === 'stepsr') { held.push(RAB(mb)); for (; n < Number(b); n++) held.push(RAB(4096)) }
  if (kind === 'max') { for (; n < Number(b); n++) held.push(new ArrayBuffer(0, { maxByteLength: mb })) }
  if (kind === 'grow') { const x = new ArrayBuffer(0, { maxByteLength: mb * Number(b) }); held.push(x); for (; n < Number(b); n++) x.resize((n + 1) * mb) }
  if (kind === 'shrink') { for (; n < Number(b); n++) { const x = RAB(mb); x.resize(0); held.push(x) } }
  if (kind === 'wasm') { for (; n < Number(b); n++) held.push(new WebAssembly.Memory({ initial: Number(a) * 16, maximum: Number(a) * 16 })) }
  if (kind === 'slow') { held.push(RAB(mb)); const [every, count, size] = b.split(',').map(Number); const w = new Int32Array(new SharedArrayBuffer(4)); for (; n < count; n++) { Atomics.wait(w, 0, 0, every); held.push(size ? new ArrayBuffer(size) : { n }) } }
  if (kind === 'slowjs') { held.push(RAB(mb)); const [every, count, objs] = b.split(',').map(Number); const w = new Int32Array(new SharedArrayBuffer(4)); for (; n < count; n++) { Atomics.wait(w, 0, 0, every); for (let i = 0; i < objs; i++) held[1] = { i } } }
  if (kind === 'free') { const [every, count, size, now] = b.split(',').map(Number); const w = new Int32Array(new SharedArrayBuffer(4)); const x = RAB(mb); if (now) x.transfer(0); for (; n < count; n++) { Atomics.wait(w, 0, 0, every); if (n === count - 1 && !now) x.transfer(0); held.push(new ArrayBuffer(size)) } }
  if (kind === 'freejs') { const [every, count, objs] = b.split(',').map(Number); const w = new Int32Array(new SharedArrayBuffer(4)); const x = RAB(mb); x.transfer(0); for (; n < count; n++) { Atomics.wait(w, 0, 0, every); for (let i = 0; i < objs; i++) held[1] = { i } } }
  if (kind === 'freetwo') { const [every, count, size] = b.split(',').map(Number); const w = new Int32Array(new SharedArrayBuffer(4)); let x = RAB(mb); x.transfer(0); for (; n < count; n++) { Atomics.wait(w, 0, 0, every); x = RAB(mb); x.transfer(0) } }
  process._rawDebug('  at-end')
  const ms = performance.now() - t
  parentPort.postMessage(`${ms.toFixed(1)} ms young ${gone.deref() ? 'STAYS' : 'gone'} old ${oldRef2.deref() ? 'STAYS' : 'gone'} code ${compiled(f) ? 'kept' : 'DROPPED'} n ${n} heap ${(process.memoryUsage().heapUsed / 1e6).toFixed(1)}`)
}
