#!/usr/bin/env node
// program.mjs [--release]: lays the built program a release ships into dist/, as scripts/dist.sh writes it. packaging/program.json pins
// it: a tarball of a dist/ (`tar -czf <file> -C dist .`) that the tests of RELEASE.md passed on, by its hash. With --release it stops
// where the sources of the program are not the ones it was built from, which needs the repository's history.
import { execFileSync, spawnSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('../', import.meta.url))
const out = join(root, 'dist')
const release = process.argv.includes('--release')
const fail = (why) => { console.error(`program.mjs: ${why}`); process.exit(1) }
const pin = JSON.parse(readFileSync(join(root, 'packaging/program.json'), 'utf8'))
if (pin.tarball === '') fail('packaging/program.json pins no program yet (packaging/RELEASE.md)')

/** What the bytes of the program come from. */
const SOURCES = ['deps.json', 'patches', 'port', 'scripts']
const git = (...args) => spawnSync('git', ['-C', root, ...args], { encoding: 'utf8' })
if (git('cat-file', '-e', `${pin.sources}^{commit}`).status !== 0) {
  if (release) fail(`the commit ${pin.sources} of the program's sources is not in this checkout: a release needs the whole history`)
} else {
  const changed = git('diff', '--name-only', pin.sources, 'HEAD', '--', ...SOURCES).stdout.split('\n').filter(Boolean)
  if (changed.length > 0) {
    const said = `the program was built from ${pin.sources.slice(0, 10)}, and its sources changed since: ${changed.slice(0, 5).join(', ')}`
    if (release) fail(`${said}. Build it anew and pin it in packaging/program.json (packaging/RELEASE.md)`)
    console.log(`note: ${said}. A release stops here.`)
  }
}

const answer = await fetch(pin.tarball)
if (!answer.ok) fail(`${pin.tarball} answered ${answer.status}`)
const bytes = Buffer.from(await answer.arrayBuffer())
const integrity = `sha512-${createHash('sha512').update(bytes).digest('base64')}`
if (integrity !== pin.integrity) fail(`${pin.tarball} is not the pinned one: it is ${integrity}`)
rmSync(out, { recursive: true, force: true })
mkdirSync(out, { recursive: true })
writeFileSync(join(out, 'pinned.tgz'), bytes)
execFileSync('tar', ['-xzf', 'pinned.tgz'], { cwd: out })
rmSync(join(out, 'pinned.tgz'))
const sha256 = createHash('sha256').update(readFileSync(join(out, 'java.wasm'))).digest('hex')
if (sha256 !== pin.sha256) fail(`java.wasm of the pinned tarball is ${sha256}, and packaging/program.json says ${pin.sha256}`)
console.log(`java.wasm  ${sha256}  in ${out}`)
