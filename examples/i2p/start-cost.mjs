#!/usr/bin/env node
// What a start of the router costs until its console answers and until a page came through its proxy, in seconds and in processor time:
//   node start-cost.mjs --site <url testnet.py printed> [--for 300] [--out <file.json>] [--threads] -- <command that runs the router>
// All processes below the command count, as watch.mjs counts them, and so does memory (PSS). After the page it goes on for --for seconds and says what was used then.
// With --threads the processor time of each kind of thread is told too, at each of the three moments. The command gets SIGTERM at the end.
import { spawn } from 'node:child_process'
import { readFileSync, readdirSync, writeFileSync } from 'node:fs'
import http from 'node:http'
import { parseArgs } from 'node:util'

const cut = process.argv.indexOf('--')
const { values: a } = parseArgs({
  args: process.argv.slice(2, cut),
  options: { site: { type: 'string' }, for: { type: 'string', default: '300' }, limit: { type: 'string', default: '900' }, out: { type: 'string' }, threads: { type: 'boolean', default: false }, console: { type: 'string', default: 'http://127.0.0.1:7657' }, proxy: { type: 'string', default: '127.0.0.1:4444' } }
})
const [command, ...args] = process.argv.slice(cut + 1)
const read = (path) => { try { return readFileSync(path, 'utf8') } catch { return '' } }
const stat = (path) => { const [, name, rest] = /^\d+ \((.*)\) (.*)$/s.exec(read(path)) ?? [null, '', '']; const f = rest.split(' '); return { name, parent: f[1], ticks: Number(f[11]) + Number(f[12]) } }
const get = (options, ms) => new Promise((resolve, reject) => {
  const asked = http.get(options, (answer) => { let body = ''; answer.setEncoding('utf8').on('data', (part) => { body += part }).on('end', () => { resolve({ status: answer.statusCode, body }) }).on('error', reject) })
  asked.setTimeout(ms, () => asked.destroy(new Error('no answer'))).on('error', reject)
})
const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

const child = spawn(command, args, { stdio: ['ignore', 'pipe', 'pipe'] })
let said = ''
for (const stream of [child.stdout, child.stderr]) stream.on('data', (part) => { said = (said + part).slice(-20000) })
let ended = false
child.on('exit', (code) => { ended = true; if (!done) { console.error(`${said}\nthe router ended: ${code}`); process.exit(1) } })
let done = false
process.on('SIGTERM', () => { done = true; child.kill('SIGTERM'); setTimeout(() => { process.exit(143) }, 3000) })
const from = Date.now()

/** Processor seconds of all below the child. A process that ended keeps what it had when last seen. */
const seen = new Map()
function used () {
  const all = readdirSync('/proc').filter((name) => /^\d+$/.test(name)).map((pid) => ({ pid, ...stat(`/proc/${pid}/stat`) }))
  const family = new Set([String(child.pid)])
  for (let grew = true; grew;) { grew = false; for (const one of all) if (family.has(one.parent) && !family.has(one.pid)) { family.add(one.pid); grew = true } }
  for (const one of all) {
    if (!family.has(one.pid)) continue
    const last = seen.get(one.pid)
    const kind = /--type=([\w-]+)/.exec(last === undefined ? read(`/proc/${one.pid}/cmdline`) : '')?.[1] ?? last?.kind ?? one.name
    seen.set(one.pid, { ticks: one.ticks, kind })
  }
  const kinds = {}
  for (const { kind, ticks } of seen.values()) kinds[kind] = Math.round((kinds[kind] ?? 0) + ticks) 
  for (const kind of Object.keys(kinds)) kinds[kind] /= 100
  const threads = {}
  if (a.threads) {
    const [main] = [...seen].filter(([, { kind }]) => kind === 'renderer' || /^(?:node|MainThread)/.test(kind)).sort((x, y) => y[1].ticks - x[1].ticks)[0] ?? []
    for (const tid of main === undefined ? [] : readdirSync(`/proc/${main}/task`)) { const one = stat(`/proc/${main}/task/${tid}/stat`); const t = (threads[one.name] ??= [0, 0, 0]); t[0]++; t[1] += one.ticks / 100; t[2] = Math.max(t[2], one.ticks / 100) }
  }
  return { cpu: Object.values(kinds).reduce((sum, one) => sum + one, 0), kinds, threads }
}
const rows = {}
function row (name) {
  const r = { after: (Date.now() - from) / 1000, ...used() }
  r.memory = Math.round([...seen.keys()].reduce((sum, pid) => sum + Number(/^Pss:\s+(\d+)/m.exec(read(`/proc/${pid}/smaps_rollup`))?.[1] ?? 0), 0) / 1024)
  rows[name] = r
  console.log(`${name}: ${r.after.toFixed(1)} s, processor ${r.cpu.toFixed(1)} s, memory ${r.memory} MB  ${Object.entries(r.kinds).sort((x, y) => y[1] - x[1]).slice(0, 3).map(([kind, s]) => `${kind} ${s}`).join(', ')}`)
  if (a.threads) for (const [thread, [n, sum, most]] of Object.entries(r.threads).sort((x, y) => y[1][1] - x[1][1]).slice(0, 12)) console.log(`    ${thread} x${n}: ${sum.toFixed(1)} s, the busiest ${most.toFixed(1)}`)
}
async function until (what, ms) { for (;;) { try { if (await what()) return true } catch {} if (Date.now() - from > ms) return false; await wait(500) } }
const beats = setInterval(used, 1000)
const limit = Number(a.limit) * 1000
const console_ = await until(async () => (await get(new URL('/', a.console), 60_000)).status < 400, limit)
row(console_ ? 'console' : 'NO console')
const [host, port] = a.proxy.split(':')
if (a.site !== undefined) {
  const page = await until(async () => (await get({ host, port, path: a.site, headers: { host: new URL(a.site).host } }, 30_000)).body.includes('orivon-jvm i2p testnet page'), limit)
  row(page ? 'page' : 'NO page')
}
await wait(Number(a.for) * 1000)
row('end')
if (a.out !== undefined) writeFileSync(a.out, JSON.stringify(rows))
clearInterval(beats)
done = true
if (!ended) { child.kill('SIGTERM'); await new Promise((resolve) => { child.on('exit', resolve); setTimeout(() => { child.kill('SIGKILL') }, 10_000).unref() }) }
process.exit(0)
