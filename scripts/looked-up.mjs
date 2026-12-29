#!/usr/bin/env node
// looked-up.mjs <object.o>: prints C that names the address of each function of the library that Java may look up by name (every one with a
// C name), for jni-lib.sh. A function whose address the library itself has is in the table of functions from the time it is loaded. Any other
// gets its place at the first look-up, which waits until every thread of the program has it too: 10 ms beside one that computes in Java, and
// for as long as it takes beside one that computes in C.
// Each is declared with its own type: wasm-ld puts a function that traps in the place of one declared otherwise.
import { readFileSync } from 'node:fs'
import { reader, sections } from './own-functions.mjs'

const TYPE = { 0x7f: 'int', 0x7e: 'long long', 0x7d: 'float', 0x7c: 'double' }
const UNDEFINED = 0x10, HIDDEN = 0x04, LOCAL = 0x02
const bytes = readFileSync(process.argv[2])
const types = [], functions = [], names = new Set(), found = []
for (const s of sections(bytes)) {
  const r = reader(bytes, s.at)
  if (s.id === 1) {
    for (let n = r.number(); n > 0; n--) { r.at++; types.push([0, 0].map(() => Array.from({ length: r.number() }, () => bytes[r.at++]))) }
  } else if (s.id === 2) {
    for (let n = r.number(); n > 0; n--) {
      r.text(); r.text()
      const kind = bytes[r.at++]
      if (kind === 0) { functions.push(r.number()); continue }
      if (kind === 1 || kind === 4) r.at++
      if (kind === 3) { r.at += 2; continue }
      const limited = r.number() & 1
      if (kind !== 4) { r.number(); if (limited) r.number() }
    }
  } else if (s.id === 3) for (let n = r.number(); n > 0; n--) functions.push(r.number())
  else if (s.id === 0 && r.text() === 'linking') {
    r.number()
    for (const part of sections(bytes, r.at, s.end)) {
      if (part.id !== 8) continue
      const t = reader(bytes, part.at)
      for (let n = t.number(); n > 0; n--) {
        const kind = t.number(), flags = t.number(), defined = !(flags & UNDEFINED)
        if (kind === 1) { t.text(); if (defined) { t.number(); t.number(); t.number() } continue }
        const index = t.number()
        const name = kind !== 3 && (defined || flags & 0x40) ? t.text() : ''
        if (kind === 0 && defined && !(flags & (HIDDEN | LOCAL)) && /^(?!_Z|__)[A-Za-z_]\w*$/.test(name) && !names.has(name)) { names.add(name); found.push([name, types[functions[index]]]) }
      }
    }
  }
}
const lines = [], list = []
for (const [name, [parameters, results]] of found) {
  if (results.length > 1 || [...parameters, ...results].some((type) => !(type in TYPE))) continue
  lines.push(`extern ${results.length === 0 ? 'void' : TYPE[results[0]]} f${list.length}(${parameters.map((type) => TYPE[type]).join(', ') || 'void'}) __asm__("${name}");`)
  list.push(`(void *) f${list.length}`)
}
if (list.length > 0) console.log(`${lines.join('\n')}\n__attribute__((used, visibility("hidden"))) void *const orivon_looked_up[] = { ${list.join(', ')} };`)
