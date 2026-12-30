// oracle.mjs [pattern]: the cases of cases.js in Node with desktop Java on the PATH, run in the folder of a built site's files; prints their answers for diff.py.
import cp from 'node:child_process'
import fs from 'node:fs'
import { makeCases } from './cases.js'
const only = process.argv[2]
const c = makeCases({ cp, fs, base: process.cwd() })
const out = {}
for (const name of Object.keys(c)) {
  if (only && !name.match(only)) continue
  try { out[name] = await c[name]() } catch (e) { out[name] = { threw: `${e.code ?? ''} ${e.message}` } }
}
process.stdout.write(`\n@@RESULTS@@${JSON.stringify(out)}\n`)
process.exit(0)
