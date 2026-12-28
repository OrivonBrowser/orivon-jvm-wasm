#!/usr/bin/env node
// A tab closed in the middle of a write, again and again, then opened once more and left alone:
//   node reopen.mjs <site> <folder> [--times 20] [--seed 1] [--writes 400] [--console http://127.0.0.1:7657] [--port 17600]
// <folder> holds the site's files after one good run. Each round opens the tab, which is gone at a random one of its first
// --writes changes of the folder, or after 40 s. After every round and at the end: the router has the identity it had, and
// the last run answers its console. Prints what each round was cut in, and every line of the router's log that is an error.
import { spawn } from 'node:child_process'
import { createHash } from 'node:crypto'
import { existsSync, readFileSync, readdirSync, statSync } from 'node:fs'
import http from 'node:http'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { parseArgs } from 'node:util'

const { values: a, positionals: [site, folder] } = parseArgs({
  allowPositionals: true,
  options: { times: { type: 'string', default: '20' }, seed: { type: 'string', default: '1' }, writes: { type: 'string', default: '400' }, console: { type: 'string', default: 'http://127.0.0.1:7657' }, port: { type: 'string', default: '17600' } }
})
const TAB = fileURLToPath(new URL('tab/tab.mjs', import.meta.url))
const data = join(folder, 'i2p-data')
let state = Number(a.seed)
const random = (most) => { state = (state * 48271) % 2147483647; return 1 + state % most }
/** 384 bytes of keys and a certificate: who the router is. */
const identity = () => { const keys = readFileSync(join(data, 'router.keys.dat')); return createHash('sha256').update(keys).digest('hex').slice(0, 16) }
const peers = () => readdirSync(join(data, 'netDb'), { recursive: true }).filter((name) => /routerInfo-.*\.dat$/.test(name) && statSync(join(data, 'netDb', name)).size > 0).length

function open (dieAt) {
  const child = spawn(process.execPath, [TAB, site, folder, '--port', a.port], { env: { ...process.env, ...(dieAt === undefined ? {} : { DIE_AT_WRITE: String(dieAt) }) }, stdio: ['ignore', 'pipe', 'inherit'] })
  let said = ''
  child.stdout.on('data', (part) => { said += part })
  return { child, ended: new Promise((resolve) => { child.on('close', resolve) }), said: () => said }
}
const answers = () => new Promise((resolve) => { http.get(new URL('/tunnels', a.console), (r) => { let body = ''; r.on('data', (part) => { body += part }).on('end', () => { resolve(body.replace(/<[^>]*>/g, ' ').replace(/&[#a-z0-9]+;/gi, ' ').replace(/\s+/g, ' ')) }) }).on('error', () => { resolve(undefined) }) })

const was = identity()
let bad = 0
console.log(`identity ${was}, ${peers()} routers known on disk`)
for (let n = 1; n <= Number(a.times); n++) {
  const at = random(Number(a.writes))
  const tab = open(at)
  const late = setTimeout(() => { tab.child.kill('SIGTERM') }, 40_000)
  await tab.ended
  clearTimeout(late)
  let now
  try { now = identity() } catch (error) { now = error.message }
  if (now !== was) bad++
  console.log(`${n}: ${/gone at .*|ended after .*/.exec(tab.said())?.[0] ?? 'ended'}; ${now === was ? 'same identity' : `IDENTITY ${now}`}, ${peers()} routers known on disk`)
}
const from = Date.now()
const tab = open()
let text
while (text === undefined && Date.now() - from < 120_000) { await new Promise((resolve) => setTimeout(resolve, 1000)); text = await answers() }
console.log(text === undefined ? 'NO CONSOLE' : `last run: console after ${Math.round((Date.now() - from) / 1000)} s; known ${/Known: (\d+)/.exec(text)?.[1]}`)
if (text === undefined || identity() !== was) bad++
// The router makes the folder with its first line, half a minute after a start.
const errors = (existsSync(join(data, 'logs')) ? readdirSync(join(data, 'logs')) : []).flatMap((name) => readFileSync(join(data, 'logs', name), 'utf8').split('\n').filter((line) => /ERROR|CRIT|Exception/.test(line)))
console.log(`${errors.length} lines of errors in the logs`)
for (const line of new Set(errors.map((one) => one.replace(/^.*?(ERROR|CRIT) /, '$1 ').slice(0, 220)))) console.log(`  ${line}`)
console.log(bad === 0 ? 'GREEN: left running, end it with SIGTERM' : `RED ${bad}`)
process.on('SIGTERM', () => { tab.child.kill('SIGTERM') })
await tab.ended
process.exit(bad === 0 ? 0 : 1)
