// What yields.sh loads into Node (its workers take it too): counts what the program asks the host by `sched_yield`, and writes the count every
// 10,000.
const { writeSync } = require('node:fs')
const Instance = WebAssembly.Instance
let count = 0
WebAssembly.Instance = new Proxy(Instance, {
  construct (target, [module, imports, ...rest], own) {
    const host = imports?.wasi_snapshot_preview1
    if (typeof host?.sched_yield === 'function') {
      const asked = host.sched_yield
      imports = { ...imports, wasi_snapshot_preview1: { ...host, sched_yield: (...a) => { if (++count % 10000 === 0) writeSync(2, `yields ${count}\n`); return asked(...a) } } }
    }
    return Reflect.construct(target, [module, imports, ...rest], own === WebAssembly.Instance ? target : own)
  }
})
