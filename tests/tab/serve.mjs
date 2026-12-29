#!/usr/bin/env node
// One process for this machine that keeps Orivon open, with a pool of tabs that each run one Java program after another, for the
// clients (client.mjs) that tests/launch.sh and tests/java.sh start. The first client starts it; it ends by itself some time after
// the last one (TAB_IDLE seconds), or at `client.mjs --stop`.
//   node serve.mjs <state folder>        ORIVON names the browser's checkout. README.md has the settings.
import { createHash, randomBytes } from 'node:crypto'
import { appendFileSync, chmodSync, existsSync, mkdirSync, readdirSync, renameSync, rmSync, writeFileSync } from 'node:fs'
import { createServer } from 'node:net'
import { availableParallelism } from 'node:os'
import { join, resolve } from 'node:path'
import { javaFiles, openBrowser } from './orivon.mjs'
import { lines, send } from './wire.mjs'

const state = resolve(process.argv[2] ?? '')
const number = (name, otherwise) => { const value = Number(process.env[name]); return process.env[name] !== undefined && value >= 0 ? value : otherwise }
/** Tabs at once, programs one tab runs, and seconds without a client. */
const MOST_TABS = number('TAB_MAX', Math.max(1, availableParallelism() - 1))
const EACH = Math.max(1, number('TAB_RUNS', 20))
const IDLE = number('TAB_IDLE', 60) * 1000
/** A file a program leaves that is larger is told of and not copied back. */
const MOST_LEFT = number('TAB_LEFT_MB', 256) << 20
/** What a page or a tab may take for its own part of a run. */
const PATIENCE = 120_000

const spool = join(state, 'spool')
mkdirSync(spool, { recursive: true })
const say = (text) => { console.log(`[${new Date().toISOString().slice(11, 23)}] ${text}`) }
const within = (ms, what, work) => {
  let timer
  return Promise.race([work, new Promise((_resolve, reject) => { timer = setTimeout(() => { reject(new Error(`${what} took over ${ms / 1000} s`)) }, ms) })]).finally(() => { clearTimeout(timer) })
}

process.on('unhandledRejection', (error) => { say(`unhandled: ${error?.stack ?? error}`) })
const began = Date.now()
const browser = await openBrowser(process.env.ORIVON, spool)
say(`Orivon ${browser.version.orivon} (Chromium ${browser.version.chrome}) is open after ${Date.now() - began} ms; at most ${MOST_TABS} tabs, ${EACH} programs each`)

// ---- The tabs

const tabs = []
const waiting = []
const counted = { runs: 0, opened: 0, died: 0 }
let numbers = 0
const javas = new Map()

/** One Java for each content of the three paths a client names. */
async function javaOf (paths) {
  const found = await javaFiles(paths, spool, browser.mostBytes)
  if (!javas.has(found.key)) javas.set(found.key, found)
  return javas.get(found.key)
}

/** A place in the pool: an origin of its own, on which one tab after another is open. */
async function openTab (site, slot) {
  const tab = { slot, site, ran: 0, busy: true, dead: undefined, run: undefined, text: '' }
  const heard = {
    said: async (message) => { await tab.run?.said(message) },
    console: (message) => { tab.text += `${message.type()}: ${message.text()}\n` },
    error: (error) => { tab.text += `pageerror: ${error.stack ?? error}\n` },
    gone: (why) => { if (tab.closing) return; tab.dead ??= why; tab.run?.lost(why) }
  }
  const from = Date.now()
  if (!slot.sites.has(site.key)) { await browser.install(`https://java-${slot.number}-${site.key}.orivon.test`, site); slot.sites.add(site.key) }
  const installed = Date.now()
  Object.assign(tab, await browser.open(`https://java-${slot.number}-${site.key}.orivon.test`, heard))
  const opened = Date.now()
  await within(PATIENCE, 'unpacking Java', tab.page.evaluate((java) => globalThis.tabJava.warm(java), site.java))
  counted.opened++
  say(`tab ${slot.number} is open: site ${installed - from} ms, page ${opened - installed} ms, Java unpacked ${Date.now() - opened} ms`)
  return tab
}

async function closeTab (tab) {
  tab.closing = true
  const at = tabs.indexOf(tab)
  if (at >= 0) tabs.splice(at, 1)
  await within(30_000, 'closing a tab', browser.close(tab)).catch((error) => { say(`tab ${tab.slot.number}: ${error.message}`) })
  tab.slot.used = false
}

const slots = Array.from({ length: MOST_TABS }, (_, at) => ({ number: at + 1, used: false, sites: new Set() }))

/** The tab a run gets: one that is free and holds the same Java, else a new one. Runs take their turn. */
async function tabFor (site, fresh) {
  for (;;) {
    let found = fresh ? undefined : tabs.find((tab) => !tab.busy && tab.dead === undefined && tab.site.key === site.key)
    if (found !== undefined) { found.busy = true; return found }
    let slot = slots.find((one) => !one.used)
    if (slot === undefined) {
      found = tabs.find((tab) => !tab.busy)
      if (found !== undefined) { found.busy = true; slot = found.slot; await closeTab(found) }
    }
    if (slot !== undefined && !slot.used) {
      slot.used = true
      for (let tries = 1; ; tries++) {
        try {
          const tab = await openTab(site, slot)
          tabs.push(tab)
          return tab
        } catch (error) {
          say(`tab ${slot.number} did not open: ${error.message}`)
          if (tries === 3) { slot.used = false; next(); throw new Error(`no tab opened: ${error.message}`) }
        }
      }
    }
    await new Promise((resolve) => { waiting.push(resolve) })
  }
}
function next () { waiting.shift()?.() }

async function letGo (tab, fresh) {
  if (fresh || tab.dead !== undefined || tab.ran >= EACH) await closeTab(tab)
  tab.busy = false
  next()
}

// ---- A run

async function serveRun (client, asked) {
  const { files, args, cwd, env, limit, fresh, java: paths } = asked
  const id = ++numbers
  const queued = Date.now()
  const site = await javaOf(paths)
  // Bytes this machine has seen are not sent again.
  const hashes = [...new Set(files.filter((file) => file.type === 'file').map((file) => file.sha256))]
  const need = hashes.filter((sha256) => !existsSync(join(spool, sha256)))
  const coming = Promise.all(need.map((sha256) => client.part(sha256)))
  client.send({ need })
  await coming
  let tab = await tabFor(site, fresh)
  const about = { id, tab: tab.slot.number, nth: tab.ran + 1, waited: Date.now() - queued }
  const text = { page: tab.text.length, browser: browser.log().length }
  const trouble = (why) => { client.send({ out: 2, data: Buffer.from(`[tab] ${why}\n`).toString('base64') }) }
  let end
  const stops = []
  try {
    if (client.closed) throw new Error('its client is gone')
    const missing = await within(PATIENCE, 'the page', tab.page.evaluate((hashes) => globalThis.tabJava.missing(hashes), hashes))
    if (missing.length > 0) {
      await tab.page.setInputFiles('#files', missing.map((sha256) => join(spool, sha256)), { timeout: PATIENCE })
      await tab.page.evaluate((hashes) => { globalThis.tabJava.take(hashes) }, missing)
    }
    let lose
    const lost = new Promise((_resolve, reject) => { lose = reject })
    lost.catch(() => {})
    tab.run = {
      said: async (message) => { if (message.id === id && !client.closed) await client.send(message) },
      lost: (why) => { lose(Object.assign(new Error(why), { lost: true })) }
    }
    let late
    let ended = false
    const kill = async (signal) => { await tab.page.evaluate(({ id, signal }) => globalThis.tabJava.kill(id, signal), { id, signal }) }
    /** Ends the program: its time ran out, or its client went. A page that does not manage it is thrown away. */
    const stop = (why) => {
      if (ended || late !== undefined) return
      late = why
      kill('SIGKILL').catch(() => {})
      stops.push(setTimeout(() => { if (!ended) { tab.dead ??= `a program did not end 15 s after SIGKILL (${why})`; lose(Object.assign(new Error(tab.dead), { lost: true })) } }, 15_000))
    }
    client.onGone = () => { stop('its client went') }
    client.onInput = (data) => { tab.page.evaluate(({ id, data }) => { globalThis.tabJava.input(id, data) }, { id, data }).catch(() => {}) }
    client.onSignal = (signal) => { kill(signal).catch(() => {}) }
    const from = Date.now()
    if (limit > 0) stops.push(setTimeout(() => { stop('timeout') }, limit * 1000))
    const running = tab.page.evaluate((what) => globalThis.tabJava.run(what), { id, java: site.java, entries: files, args, cwd, env })
    running.catch(() => {})
    const answer = running.then((value) => { ended = true; return value })
    end = await Promise.race([answer, lost])
    if (late !== undefined) end.late = late
    end.whole = Date.now() - from
    await Promise.race([within(PATIENCE * 5, 'giving back the files', tab.page.evaluate(({ id, most }) => globalThis.tabJava.gather(id, most), { id, most: MOST_LEFT })), lost])
    if (end.error !== undefined) trouble(`Java did not start: ${end.error}`)
  } catch (error) {
    if (client.closed) end ??= { error: 'its client is gone' }
    else {
      const how = tab.dead ?? error.message
      tab.dead ??= how
      end = { ...end, died: how }
      trouble(`the tab was thrown away: ${how}`)
    }
  }
  for (const timer of stops) clearTimeout(timer)
  tab.run = undefined
  tab.ran++
  counted.runs++
  if (end.died !== undefined) counted.died++
  const memory = tab.dead === undefined ? await browser.memoryOf(tab.url) : null
  const status = end.died !== undefined || end.error !== undefined ? 125 : end.late === 'timeout' ? 124 : end.signal === null ? end.code : 128 + end.number
  const record = { ...about, status, ...end, memory, args: args.slice(-6).join(' ').slice(0, 200) }
  appendFileSync(join(state, 'runs.jsonl'), `${JSON.stringify(record)}\n`)
  client.send({
    end: status,
    log: `run ${id} in tab ${about.tab}, its program number ${about.nth}: status ${status}, waited ${about.waited} ms, first output after ${Math.round(end.first ?? -1)} ms, ran ${Math.round(end.ms ?? -1)} ms, ` +
      `the tab's process holds ${memory?.now ?? '?'} MB (most ${memory?.peak ?? '?'})${end.died === undefined ? '' : `\nTHE TAB DIED: ${end.died}`}\n--- the page's console\n${tab.text.slice(text.page)}--- the browser's log, of every tab\n${browser.log().slice(text.browser)}`
  })
  client.finish()
  await letGo(tab, fresh)
}

// ---- The clients

const token = randomBytes(16).toString('hex')
const clients = new Set()
let idle
function watch () {
  clearTimeout(idle)
  if (clients.size === 0) idle = setTimeout(() => { void finish('no client') }, IDLE)
}

const server = createServer((socket) => {
  socket.setNoDelay(true)
  const waits = new Map()
  const parts = new Map()
  const client = {
    closed: false,
    send: (message) => send(socket, message),
    finish: () => { socket.end() },
    /** Resolves when the file with this hash is in the spool. */
    part: (sha256) => new Promise((resolve, reject) => { waits.set(sha256, { resolve, reject }) })
  }
  let known = false
  const gone = () => {
    if (client.closed) return
    client.closed = true
    for (const { reject } of waits.values()) reject(new Error('its client is gone'))
    client.onGone?.()
    clients.delete(client)
    watch()
  }
  socket.on('error', gone)
  socket.on('close', gone)
  lines(socket, (message) => {
    if (!known) {
      if (message.token !== token) { socket.destroy(); return }
      known = true
      clients.add(client)
      clearTimeout(idle)
    }
    if (message.stop === true) { void finish('asked to'); socket.end(); return }
    if (message.count === true) { client.send({ counted, tabs: tabs.map((tab) => ({ tab: tab.slot.number, ran: tab.ran, busy: tab.busy })), version: browser.version, state }); socket.end(); return }
    if (message.run !== undefined) {
      serveRun(client, message.run).catch((error) => {
        say(`a run failed: ${error.stack}`)
        client.send({ out: 2, data: Buffer.from(`[tab] ${error.message}\n`).toString('base64') })
        client.send({ end: 125, log: String(error.stack) })
        socket.end()
      })
    } else if (message.blob !== undefined) {
      const sha256 = message.blob
      const list = parts.get(sha256) ?? []
      parts.set(sha256, list)
      list.push(Buffer.from(message.data, 'base64'))
      if (message.last !== true) return
      parts.delete(sha256)
      const bytes = Buffer.concat(list)
      const wait = waits.get(sha256)
      waits.delete(sha256)
      if (createHash('sha256').update(bytes).digest('hex') !== sha256) { wait?.reject(new Error('a file changed while it was read')); return }
      const path = join(spool, sha256)
      writeFileSync(`${path}.${numbers}.new`, bytes)
      renameSync(`${path}.${numbers}.new`, path)
      wait?.resolve()
    } else if (message.input !== undefined) client.onInput?.(message.input)
    else if (message.signal !== undefined) client.onSignal?.(message.signal)
  })
})
await new Promise((resolve) => { server.listen(0, '127.0.0.1', resolve) })
const address = join(state, 'server.json')
writeFileSync(`${address}.new`, JSON.stringify({ port: server.address().port, token, pid: process.pid }))
chmodSync(`${address}.new`, 0o600)
renameSync(`${address}.new`, address)
watch()

let finishing = false
async function finish (why) {
  if (finishing) return
  finishing = true
  rmSync(address, { force: true })
  say(`ends: ${why}; ${JSON.stringify(counted)}`)
  server.close()
  await within(60_000, 'closing the browser', browser.end()).catch((error) => { say(error.message) })
  // The packed files of Java stay for the next start.
  for (const name of readdirSync(spool)) if (!name.endsWith('.gz')) rmSync(join(spool, name), { force: true })
  process.exit(0)
}
for (const signal of ['SIGTERM', 'SIGINT', 'SIGHUP']) process.on(signal, () => { void finish(signal) })
browser.app.on('close', () => { if (!finishing) { say('THE BROWSER ENDED BY ITSELF'); rmSync(address, { force: true }); process.exit(1) } })
