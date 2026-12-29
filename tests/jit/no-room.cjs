// The engine has no memory for some of the modules that Java makes as it runs: `node --require` this file, which its workers take too, as a run in Node by tests/java.sh does with
//   NODE_FLAGS="--require=<this file>" NO_ROOM=5 tests/java.sh ...
// Every NO_ROOM-th small module that uses a table of the program is refused as an engine without memory does. The answers have to be the same, and the method is
// compiled all the same: a thread that found no room interprets for a second. Each refusal is a line on standard error.
const every = Number(process.env.NO_ROOM ?? 5), Module = WebAssembly.Module
let seen = 0
WebAssembly.Module = new Proxy(Module, {
  construct (target, [bytes, ...rest], own) {
    if (bytes.byteLength < 1 << 20 && bytes.byteLength > 150 && ++seen % every === 0) {
      process.stderr.write(`no room for module ${seen} of this thread\n`)
      throw new RangeError('WebAssembly.Module(): Out of memory: Cannot allocate more code space')
    }
    return Reflect.construct(target, [bytes, ...rest], own === WebAssembly.Module ? target : own)
  }
})
