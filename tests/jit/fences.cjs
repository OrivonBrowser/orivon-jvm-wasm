// What fences.sh loads into Node (its workers take it too): says of each method that Java compiles how many times the made code has `atomic.fence`.
// The names are in the modules with -XX:+PrintWasmJIT alone.
// Written at once: what a Worker gives to process.stderr is lost when the program ends first.
const { writeSync } = require('node:fs')
const Module = WebAssembly.Module
const say = (bytes) => {
  let at = 8, bodies = [], names = []
  const leb = () => { let v = 0, s = 0, b; do { b = bytes[at++]; v |= (b & 127) << s; s += 7 } while (b & 128); return v >>> 0 }
  const text = () => { const n = leb(); at += n; return Buffer.from(bytes.slice(at - n, at)).toString() }
  while (at < bytes.length) {
    const id = bytes[at++], end = leb() + at
    if (id === 10) for (let n = leb(); n > 0; n--) { const size = leb(); bodies.push(bytes.slice(at, at + size)); at += size }
    if (id === 0 && text() === 'name') { at++; leb(); for (let n = leb(); n > 0; n--) { const i = leb(); names[i] = text() } }
    at = end
  }
  names.forEach((name, i) => {
    let n = 0; const b = bodies[i]
    for (let k = 0; k + 2 < b.length; k++) if (b[k] === 0xfe && b[k + 1] === 3 && b[k + 2] === 0) n++
    writeSync(2, `fences ${n} in ${name}\n`)
  })
}
WebAssembly.Module = new Proxy(Module, {
  construct (target, [bytes, ...rest], own) {
    if (bytes.byteLength < 1 << 20) { try { say(Uint8Array.from(ArrayBuffer.isView(bytes) ? bytes : new Uint8Array(bytes))) } catch (e) { process.stderr.write(`fences: ${e}\n`) } }
    return Reflect.construct(target, [bytes, ...rest], own === WebAssembly.Module ? target : own)
  }
})
