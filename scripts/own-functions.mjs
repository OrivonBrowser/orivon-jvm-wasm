#!/usr/bin/env node
// own-functions.mjs <object.o> [<library.so>...]: makes the library linked from <object.o> call its own copy of each inline function and
// template, for jni-lib.sh. C++ gives every object that uses one a weak copy, and wasm-ld lets whatever was loaded first take the place of a
// weak function (even with -Bsymbolic), but never of the data it works on: half of the C++ library would be Java's, which has one too, and a
// class named Node or Thread would get the functions of HotSpot's. A function one of the <library.so> has too stays shared with it, as on Linux.
// The object is what `wasm-ld -r` made of all of the library's parts: in one object no second copy is left to clash with.
import { readFileSync, realpathSync, writeFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

const WEAK = 1, BINDING = 3, UNDEFINED = 0x10, NAMED = 0x40
const FUNCTION = 0, DATA = 1, SECTION = 3, SYMBOL_TABLE = 8, EXPORTS = 7

export function reader (bytes, at = 0) {
  const r = {
    get at () { return at },
    set at (to) { at = to },
    number () { let n = 0, shift = 1, b; do { b = bytes[at++]; n += (b & 127) * shift; shift *= 128 } while (b & 128); return n },
    text () { const size = r.number(); at += size; return bytes.toString('utf8', at - size, at) }
  }
  return r
}
export function * sections (bytes, from = 8, to = bytes.length) {
  for (const r = reader(bytes, from); r.at < to;) { const id = r.number(), size = r.number(); yield { id, at: r.at, end: r.at + size }; r.at += size }
}
function exported (file) {
  const bytes = readFileSync(file), names = new Set()
  for (const s of sections(bytes)) {
    if (s.id !== EXPORTS) continue
    const r = reader(bytes, s.at)
    for (let n = r.number(); n > 0; n--) { names.add(r.text()); r.at++; r.number() }
  }
  return names
}

function main () {
  const [object, ...libraries] = process.argv.slice(2)
  const shared = new Set(libraries.flatMap((file) => [...exported(file)]))
  const bytes = readFileSync(object)
  let own = 0, seen = false
  for (const s of sections(bytes)) {
    if (s.id !== 0) continue
    const head = reader(bytes, s.at)
    if (head.text() !== 'linking') continue
    if (head.number() !== 2) throw new Error(`own-functions.mjs: ${object} is of another version of the linker's format`)
    for (const part of sections(bytes, head.at, s.end)) {
      if (part.id !== SYMBOL_TABLE) continue
      seen = true
      const r = reader(bytes, part.at)
      for (let n = r.number(); n > 0; n--) {
        const kind = r.number(), flagsAt = r.at, flags = r.number(), defined = !(flags & UNDEFINED)
        let name = ''
        if (kind === DATA) { r.text(); if (defined) { r.number(); r.number(); r.number() } continue }
        r.number()
        if (kind !== SECTION && (defined || flags & NAMED)) name = r.text()
        if (kind === FUNCTION && defined && (flags & BINDING) === WEAK && !shared.has(name)) { bytes[flagsAt] &= ~WEAK; own++ }
      }
    }
  }
  if (!seen) throw new Error(`own-functions.mjs: ${object} is no object of wasm-ld -r`)
  if (own) writeFileSync(object, bytes)
}

// looked-up.mjs reads objects by the functions above.
if (realpathSync(process.argv[1]) === fileURLToPath(import.meta.url)) main()
