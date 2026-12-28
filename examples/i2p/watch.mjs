#!/usr/bin/env node
// What a router does over time, a row of a table each --every seconds until --for seconds have passed:
//   node watch.mjs --pid <process> [--site <url>] [--every 300] [--for 3600] [--console ...] [--proxy ...]
// <process> is what runs it: all below it is counted together (a browser's processes, or Node alone). Memory is the
// proportional share (PSS), so what processes share counts once. "page" is the time in ms the page of --site took through
// the proxy, or why it did not come.
import { readFileSync, readdirSync } from 'node:fs'
import http from 'node:http'
import { parseArgs } from 'node:util'

const { values: a } = parseArgs({
  options: {
    pid: { type: 'string' }, site: { type: 'string' }, every: { type: 'string', default: '300' }, for: { type: 'string', default: '3600' },
    console: { type: 'string', default: 'http://127.0.0.1:7657' }, proxy: { type: 'string', default: '127.0.0.1:4444' }
  }
})
const get = (options) => new Promise((resolve, reject) => {
  const asked = http.get(options, (answer) => { let body = ''; answer.setEncoding('utf8').on('data', (part) => { body += part }).on('end', () => { resolve({ status: answer.statusCode, body }) }).on('error', reject) })
  asked.setTimeout(90_000, () => asked.destroy(new Error('no answer in 90 s'))).on('error', reject)
})
const read = (path) => { try { return readFileSync(path, 'utf8') } catch { return '' } }

function processes () {
  const all = readdirSync('/proc').filter((name) => /^\d+$/.test(name)).map((pid) => {
    const fields = read(`/proc/${pid}/stat`).replace(/^.*\) /s, '').split(' ')
    return { pid, parent: fields[1], ticks: Number(fields[11]) + Number(fields[12]), threads: Number(fields[17]) }
  })
  const family = new Set([a.pid])
  for (let grew = true; grew;) { grew = false; for (const one of all) if (family.has(one.parent) && !family.has(one.pid)) { family.add(one.pid); grew = true } }
  return all.filter((one) => family.has(one.pid))
}

async function row (since) {
  const list = processes()
  const memory = list.reduce((sum, { pid }) => sum + Number(/^Pss:\s+(\d+)/m.exec(read(`/proc/${pid}/smaps_rollup`))?.[1] ?? 0), 0)
  const out = { minutes: Math.round((Date.now() - since) / 6000) / 10, memory: Math.round(memory / 1024), cpu: list.reduce((sum, one) => sum + one.ticks, 0) / 100, threads: list.reduce((sum, one) => sum + one.threads, 0) }
  try {
    const text = (await get(new URL('/tunnels', a.console))).body.replace(/<[^>]*>/g, ' ').replace(/&[#a-z0-9]+;/gi, ' ').replace(/\s+/g, ' ')
    for (const label of ['Known', 'Active', 'Exploratory', 'Client', 'Participating']) out[label] = Number(new RegExp(`${label}: (\\d+)`).exec(text)?.[1] ?? NaN)
  } catch (error) { out.Known = error.message }
  if (a.site !== undefined) {
    const [host, port] = a.proxy.split(':')
    const from = Date.now()
    out.page = await get({ host, port, path: a.site, headers: { host: new URL(a.site).host } }).then(({ status }) => (status === 200 ? Date.now() - from : `HTTP ${status}`), (error) => error.message)
  }
  return out
}

const start = Date.now()
let before
console.log('| min | known | active | exploratory | client | participating | memory MB | processor s | cores since | threads | page ms |\n|---|---|---|---|---|---|---|---|---|---|---|')
for (let n = 0; ; n++) {
  const r = await row(start)
  const cores = before === undefined ? '' : ((r.cpu - before.cpu) / ((r.minutes - before.minutes) * 60)).toFixed(2)
  console.log(`| ${r.minutes} | ${r.Known} | ${r.Active} | ${r.Exploratory} | ${r.Client} | ${r.Participating} | ${r.memory} | ${r.cpu.toFixed(0)} | ${cores} | ${r.threads} | ${r.page ?? ''} |`)
  before = r
  const next = start + (n + 1) * Number(a.every) * 1000
  if (next > start + Number(a.for) * 1000) break
  await new Promise((resolve) => setTimeout(resolve, Math.max(0, next - Date.now())))
}
