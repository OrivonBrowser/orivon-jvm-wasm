#!/usr/bin/env node
// Keeps what one start of Java is given, for replay.mjs to run again on a machine that lacks what the tests' scripts need (Windows).
// launch.sh and java.sh call it where LAUNCH_SAVE names a folder, and put the output, the status and the input beside it.
//   save.mjs <folder> <what client.mjs takes>        prints the name of the entry
import { createHash } from 'node:crypto'
import { copyFileSync, existsSync, mkdirSync, renameSync, writeFileSync } from 'node:fs'
import { basename, join, resolve } from 'node:path'
import { filesOf, javaPaths } from './session.mjs'
import { askedOf } from './asked.mjs'

const [folder, ...argv] = process.argv.slice(2)
const { asked, args } = askedOf(argv)
mkdirSync(join(folder, 'files'), { recursive: true })
const { files, sources } = filesOf(resolve(asked.root), asked)
for (const [sha256, path] of sources) {
  const at = join(folder, 'files', sha256)
  if (existsSync(at)) continue
  copyFileSync(path, `${at}.${process.pid}`)
  renameSync(`${at}.${process.pid}`, at)
}
// Which program this start was for, by name: one that loads libraries does not run on the other. Java laid into <root> has no such name.
const wasm = basename(javaPaths(resolve(asked.root)).wasm)
const entry = { files, args, cwd: asked.cwd, env: asked.env, limit: Number(asked.seconds), ...(wasm.endsWith('.wasm') ? { wasm } : {}) }
const name = `${createHash('sha256').update(JSON.stringify(entry)).digest('hex').slice(0, 16)}-${process.pid}`
writeFileSync(join(folder, `${name}.json`), JSON.stringify(entry))
console.log(name)
