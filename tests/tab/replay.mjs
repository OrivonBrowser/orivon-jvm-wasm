#!/usr/bin/env node
// Runs in tabs what LAUNCH_SAVE=<folder> kept elsewhere, and holds standard output and status to what they were there:
//   ORIVON=... JAVA_WASM=... JAVA_HOME_IMAGE=... node replay.mjs <folder> [<k> <n>]        the k-th of n shares (from 1)
// A start kept with another program than JAVA_WASM names (java-pic.wasm) gets the file of that name beside it.
// It needs Node alone. A line for each program: `ok`, or `DIFF` with the first line that is not the same. Of a line `BENCH <name> <hash> ...`
// only the name and the hash are held: what follows are this machine's own times and sizes. JOBS (3) run at once.
import { readFileSync, readdirSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { javaPaths, runInTab } from './session.mjs'

const [folder, k = '1', n = '1'] = process.argv.slice(2)
const all = readdirSync(folder).filter((name) => name.endsWith('.status')).map((name) => name.slice(0, -7)).sort()
const mine = all.filter((_name, at) => at % Number(n) === Number(k) - 1)
const count = { ok: 0, bad: 0 }
// latin1 keeps every byte, whatever the program wrote.
const held = (bytes) => bytes.toString('latin1').replace(/^(BENCH \S+ \S+).*$/gm, '$1')

async function one (name) {
  const read = (end) => readFileSync(join(folder, `${name}.${end}`))
  const { files, wasm, ...asked } = JSON.parse(read('json'))
  const java = javaPaths()
  if (wasm !== undefined) java.wasm = join(dirname(java.wasm), wasm)
  const wanted = { out: read('out'), status: Number(String(read('status'))) }
  const outs = [undefined, [], []]
  const began = Date.now()
  const { end, log } = await runInTab({ files, ...asked, fresh: process.env.LAUNCH_TAB_FRESH === '1', java }, {
    sources: new Map(files.filter((file) => file.type === 'file').map(({ sha256 }) => [sha256, join(folder, 'files', sha256)])),
    left: () => {},
    out: (fd, bytes) => { outs[fd].push(bytes) },
    input: (give) => { const input = read('in'); if (input.length > 0) void give(input); void give(null) }
  })
  const out = Buffer.concat(outs[1])
  const what = `${asked.args.slice(-4).join(' ').slice(0, 160)} (${name}, ${Date.now() - began} ms)`
  // OpenJDK's tests answer by their status, and what the compiler says of its own work differs from run to run.
  const said = !asked.args.some((arg) => arg.startsWith('-Dtest.name=') || arg === '-XX:+PrintWasmJIT')
  if (end === wanted.status && (!said || held(out) === held(wanted.out))) { count.ok++; console.log(`ok ${what}`); return }
  count.bad++
  const [here, there] = [out, wanted.out].map((bytes) => Buffer.from(held(bytes), 'latin1').toString('utf8').split('\n'))
  const at = there.findIndex((line, number) => line !== here[number])
  console.log(`DIFF ${what}: status ${end}, wanted ${wanted.status}${at < 0 || !said ? '' : `; line ${at + 1} is ${JSON.stringify(here[at]?.slice(0, 200))}, wanted ${JSON.stringify(there[at].slice(0, 200))}`}`)
  for (const line of [...Buffer.concat(outs[2]).toString('utf8').split('\n').slice(-12), log.split('\n')[0]]) if (line !== '') console.log(`  ! ${line.slice(0, 240)}`)
}

const next = mine.values()
await Promise.all(Array.from({ length: Number(process.env.JOBS ?? 3) }, async () => { for (const name of next) await one(name) }))
console.log(`total: ${count.ok} ok, ${count.bad} failed of share ${k} of ${n}`)
process.exit(count.bad === 0 ? 0 : 1)
