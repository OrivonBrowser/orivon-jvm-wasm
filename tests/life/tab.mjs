// What the programs of this folder share: Orivon with a site of build.sh open in a tab, Java started there, and what is left of it seen from outside.
// Each is run by run.sh, as an ordinary user under xvfb, in the browser's checkout (ORIVON). SITES is build.sh's folder; OUT takes one line of JSON for each case.
import { execFileSync } from 'node:child_process'
import { appendFileSync, mkdirSync, readFileSync, readdirSync } from 'node:fs'
import { connect } from 'node:net'
import { dirname, join } from 'node:path'
import { pathToFileURL } from 'node:url'

const { ORIVON, SITES, OUT = '/tmp/life.jsonl' } = process.env
const helper = async (path) => await import(pathToFileURL(join(ORIVON, path)).href)
const { launchShell } = await helper('test/support/qa-helpers.ts')
const { installFolder, serveFolder } = await helper('test/app-loading/built-site-support.ts')
const { closeElectronApp, clickAddressBarRetrying } = await helper('test/support/e2e-helpers.ts')
const questions = await helper('test/support/question-support.ts')
const { tabIds } = await helper('test/support/smoke-helpers.mjs')
const { assertNoElectronSurvivors } = await helper('test/support/launch-electron.mjs')
export { questions, serveFolder, tabIds, clickAddressBarRetrying }

export const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))
/** Asks `what` until it answers something true, `ms` at most; its last answer. */
export async function until (what, ms = 60_000, every = 100) {
  const end = Date.now() + ms
  for (;;) { const got = await what(); if (got || Date.now() > end) return got; await sleep(every) }
}

mkdirSync(dirname(OUT), { recursive: true })
const results = []
/** One case: `ok` and what was seen. A case that throws is a failed one, and the next goes on. */
export function record (name, ok, seen = {}) {
  results.push({ name, ok })
  const line = JSON.stringify({ at: new Date().toISOString().slice(11, 19), name, ok, ...seen })
  appendFileSync(OUT, `${line}\n`)
  console.log(`## ${ok ? 'ok  ' : 'FAIL'} ${name} ${JSON.stringify(seen).slice(0, 600)}`)
}
const only = process.env.ONLY === undefined ? undefined : new RegExp(process.env.ONLY)
export async function test (name, run) {
  if (only !== undefined && !only.test(name)) return
  try { const { ok, ...seen } = await run(); record(name, ok, seen) } catch (error) { record(name, false, { threw: String(error.message ?? error).slice(0, 500) }) }
}
export function finish () { const bad = results.filter(({ ok }) => !ok); console.log(`## ${results.length - bad.length} of ${results.length} as they should be${bad.length ? `; not: ${bad.map(({ name }) => name).join(', ')}` : ''}`) }

/** Whether something listens on a port of this computer. */
export const open = (port) => new Promise((resolve) => { const s = connect(port, '127.0.0.1', () => { s.destroy(); resolve(true) }); s.on('error', () => { resolve(false) }) })

export class Browser {
  static async start (options = {}) {
    const self = new Browser()
    const { app, chrome } = await launchShell({ sandbox: process.env.TAB_SANDBOX === '1', ...options, env: { ORIVON_DEV_ORIGINS: '0', ...(options.env ?? {}) } })
    Object.assign(self, { app, chrome })
    self.profile = await app.evaluate(({ app }) => app.getPath('userData'))
    self.pid = await app.evaluate(() => process.pid)
    await questions.stubNativeDialogs(app)
    return self
  }

  /** The site held as an installed one, with every permission its manifest asks. */
  async install (name, origin = `https://java-${name}.orivon.test`, dir = join(SITES, name, 'dist')) {
    const got = await installFolder(this.app, origin, dir)
    if (!(got.pinned && got.registered && got.granted)) throw new Error(`not installed: ${JSON.stringify(got)}`)
    // Granted with the ports the manifest names, as a person who says yes grants them.
    const manifest = JSON.parse(readFileSync(join(dir, '.well-known/orivon.json'), 'utf8')), { tcp } = manifest.capabilities.net
    for (const [capability, patterns] of [['tcp.connect', tcp.connect], ['tcp.listen.local', tcp.listen.local]]) await this.app.evaluate(async (_electron, asked) => { await globalThis.__orivonDevGrant(asked) }, { origin, manifest, capability, patterns })
    return origin
  }

  async #contents () { return await this.app.evaluate(({ webContents }) => webContents.getAllWebContents().map((one) => ({ id: one.id, url: one.isDestroyed() ? '' : one.getURL() }))) }

  /** `url` in the tab in front, or in a new one; the tab, by the id of its contents, which outlives what Playwright knows of it. */
  async go (url, { beside = false, ready = true } = {}) {
    const before = beside ? (await this.#contents()).map(({ id }) => id) : []
    if (beside) { const n = (await tabIds(this.chrome)).length; await this.chrome.click('#new-tab'); await until(async () => (await tabIds(this.chrome)).length > n) }
    await clickAddressBarRetrying(this.chrome, url)
    const found = await until(async () => (await this.#contents()).filter((one) => one.url === url && !before.includes(one.id)).at(-1), 30_000)
    if (!found) throw new Error(`no tab shows ${url}: ${JSON.stringify(await this.#contents())}`)
    const tab = new Tab(this, found.id, url)
    tab.key = await this.chrome.evaluate(() => document.querySelector('.tab.active')?.getAttribute('data-id'))
    if (ready) await tab.ready()
    return tab
  }

  /** What the console of a tab says from now on. */
  async console (tab) { return await this.app.evaluate(({ webContents }, id) => { const said = (globalThis.lifeSaid ??= {})[id] = []; webContents.fromId(id).on('console-message', (event) => { said.push(`${event.level}: ${event.message}`) }) }, tab.id) }
  async said (tab) { return await this.app.evaluate((_electron, id) => globalThis.lifeSaid?.[id] ?? [], tab.id) }

  /** Every process of the browser with its proportional share of memory (MB), its kind and its threads. */
  processes () { return processesOf(this.pid) }

  async close (options) { await closeElectronApp(this.app, undefined, options); this.left = await assertNoElectronSurvivors() }
}

export function processesOf (root) {
  const all = new Map()
  for (const name of readdirSync('/proc')) {
    if (!/^\d+$/.test(name)) continue
    try { const stat = readFileSync(`/proc/${name}/stat`, 'utf8'); all.set(Number(name), Number(stat.slice(stat.lastIndexOf(')') + 2).split(' ')[1])) } catch {}
  }
  const mine = [...all.keys()].filter((pid) => { for (let p = pid; p > 1; p = all.get(p)) if (p === root) return true; return false })
  return mine.flatMap((pid) => {
    try {
      const line = readFileSync(`/proc/${pid}/cmdline`, 'utf8').replaceAll('\0', ' ')
      const pss = Math.round(Number(/^Pss:\s+(\d+)/m.exec(readFileSync(`/proc/${pid}/smaps_rollup`, 'utf8'))?.[1] ?? 0) / 1024)
      return [{ pid, type: /--type=(\S+)/.exec(line)?.[1] ?? 'browser', pss, threads: readdirSync(`/proc/${pid}/task`).length }]
    } catch { return [] }
  })
}

/** Which part of one core a process used in the last `ms`: a program that was ended and runs on is seen here. */
export async function busy (pid, ms = 1000) {
  const ticks = () => { try { const stat = readFileSync(`/proc/${pid}/stat`, 'utf8'); const f = stat.slice(stat.lastIndexOf(')') + 2).split(' '); return Number(f[11]) + Number(f[12]) } catch { return NaN } }
  const before = ticks(); await sleep(ms); return Math.round((ticks() - before) * 1000 / ms) / 100
}

/** How long (ms) until a process uses almost nothing, `most` at most. The engine takes about 2 s to end a Worker that only computes. */
export async function quiet (pid, most = 6000) { const began = Date.now(); while (Date.now() - began < most) { const now = Date.now() - began; if (await busy(pid, 250) < 0.15) return now } return Infinity }

export class Tab {
  constructor (browser, id, url) { Object.assign(this, { browser, id, url }) }

  /** Runs `code` (an expression, or a function and its arguments) in the page. */
  async run (code, ...args) {
    const text = typeof code === 'function' ? `(${code})(...${JSON.stringify(args)})` : code
    const got = await this.browser.app.evaluate(async ({ webContents }, [id, text]) => {
      const one = webContents.fromId(id)
      if (one === undefined || one.isDestroyed()) return { gone: true }
      return await Promise.race([one.executeJavaScript(`Promise.resolve(${text}).then((value) => ({ value }), (error) => ({ error: String(error) }))`), new Promise((resolve) => setTimeout(() => { resolve({ error: 'the page did not answer in 60 s' }) }, 60_000))])
    }, [this.id, text])
    if (got.gone) throw new Error('the tab is gone')
    if (got.error !== undefined) throw new Error(got.error)
    return got.value
  }

  /** A click as a person's: with no gesture the engine marks the entry left behind as one that going back skips. */
  async click (id) { await this.browser.app.evaluate(({ webContents }, [to, id]) => { void webContents.fromId(to).executeJavaScript(`document.getElementById(${JSON.stringify(id)}).click()`, true) }, [this.id, id]) }

  /** `code` run in every Worker of the page, and theirs, before its own script; how many console lines of them began with `counted`. Call before the program starts. */
  async inWorkers (code, counted) {
    await this.browser.app.evaluate(async ({ webContents }, [id, code, counted]) => {
      const d = webContents.fromId(id).debugger; d.attach('1.3'); globalThis.lifeCounted = 0
      const follow = async (session) => { await d.sendCommand('Target.setAutoAttach', { autoAttach: true, waitForDebuggerOnStart: true, flatten: true }, session) }
      d.on('message', (_event, method, params, session) => {
        if (method === 'Runtime.consoleAPICalled' && String(params.args[0]?.value).startsWith(counted)) globalThis.lifeCounted++
        if (method !== 'Target.attachedToTarget') return
        const its = params.sessionId
        void (async () => {
          try { await follow(its); await d.sendCommand('Runtime.enable', {}, its); await d.sendCommand('Runtime.evaluate', { expression: code }, its) } catch {}
          await d.sendCommand('Runtime.runIfWaitingForDebugger', {}, its).catch(() => {})
        })()
      })
      await follow()
    }, [this.id, code, counted])
  }
  async counted () { return await this.browser.app.evaluate(() => globalThis.lifeCounted) }

  async ready () { if (!await until(async () => await this.run('globalThis.life !== undefined && document.getElementById("ready")?.textContent === "Ready"').catch(() => false), 60_000)) throw new Error('the page is not ready') }
  async main (what, ...args) { return await this.browser.app.evaluate(async ({ webContents }, [id, what, args]) => await webContents.fromId(id)[what](...args), [this.id, what, args]) }
  async pid () { return await this.main('getOSProcessId') }
  async memory () { const pid = await this.pid(); return this.browser.processes().find((one) => one.pid === pid) }

  async java (name, main, args = [], options = {}) { await this.run((...a) => { globalThis.life.run(...a) }, name, main, args, options) }
  async state (name) { return await this.run((n) => globalThis.life.state(n), name) }
  async life (what, ...args) { return await this.run((what, args) => globalThis.life[what](...args), what, args) }
  async says (name, text, ms = 60_000) {
    const got = await until(async () => { const s = await this.state(name); return s.out.includes(text) || s.ended !== undefined ? s : undefined }, ms)
    if (got === undefined || !got.out.includes(text)) throw new Error(`"${text}" was not said: ${JSON.stringify(await this.state(name))}`.slice(0, 600))
    return got
  }

  async ended (name, ms = 120_000) { return await until(async () => { const s = await this.state(name); return s?.ended === undefined ? undefined : s }, ms, 50) ?? await this.state(name) }
  async whole (name, main, args = [], options = {}, ms) { await this.java(name, main, args, options); return await this.ended(name, ms) }
  async reload () { await this.main('reload').catch(() => {}); await sleep(300); await this.ready() }
  async close () { await this.browser.chrome.click(`[data-id="${this.key}"] .close`) }
}
export { execFileSync }
