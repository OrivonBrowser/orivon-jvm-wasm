// Orivon as a person has it. Playwright starts Chromium with no throttling of what is in the back, with no cache of pages gone back to, and holds each page for visible: nothing about a tab
// nobody looks at can be learned that way. Here Orivon is started plainly and driven from its main process alone; a page has no debugger on it. Same shape as tab.mjs's Browser.
import { spawn } from 'node:child_process'
import { cpSync, mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { Browser, Tab, processesOf, sleep, until } from './tab.mjs'

const ENV = { ORIVON_DEV_ORIGINS: '0', ORIVON_INTRO: 'off', ORIVON_DEFAULT_PROFILE: 'off', ORIVON_TELEMETRY: 'off', ORIVON_TELEMETRY_URL: 'http://127.0.0.1:9/', ORIVON_UPDATE_CHECK: 'off', ORIVON_SECURE_DNS: 'off', ORIVON_TEST_WALLET_MNEMONIC: 'test test test test test test test test test test test junk', PULSE_SERVER: 'unix:/nonexistent', ORIVON_WINDOW_NO_FOCUS: '0' }

export class Raw {
  /** `profile`: one a Browser of tab.mjs has installed the sites in and closed, keeping it. */
  static async start (profile, args = [], env = {}) {
    const self = new Raw(); self.profile = profile
    self.child = spawn(join(process.env.ORIVON, 'node_modules/electron/dist/electron'), ['-r', fileURLToPath(new URL('raw-main.cjs', import.meta.url)), '--inspect=127.0.0.1:0', ...(process.env.TAB_SANDBOX === '1' ? [] : ['--no-sandbox']), '.', `--user-data-dir=${profile}`, '--password-store=basic', '--alsa-output-device=null', '--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1, EXCLUDE localhost', ...args], { cwd: process.env.ORIVON, env: { ...process.env, ...ENV, ORIVON_TELEMETRY_HOME: join(profile, 'telemetry-home'), ORIVON_TEST_IMPORT_HOME: join(profile, 'none'), ...env } })
    self.pid = self.child.pid; self.log = ''
    self.child.stdout.on('data', (d) => { self.log += d }); self.child.stderr.on('data', (d) => { self.log += d })
    self.child.on('exit', (code, signal) => { self.ended = { code, signal } })
    const address = await until(() => /ws:\/\/\S+/.exec(self.log)?.[0], 30_000)
    if (!address) throw new Error(`no main process: ${self.log.slice(-500)}`)
    self.ws = new WebSocket(address); self.waiting = new Map(); self.n = 0
    await new Promise((resolve, reject) => { self.ws.onopen = resolve; self.ws.onerror = reject })
    self.ws.onmessage = ({ data }) => { const m = JSON.parse(data); self.waiting.get(m.id)?.(m); self.waiting.delete(m.id) }
    self.app = { evaluate: async (fn, arg) => {
      const id = ++self.n
      const m = await new Promise((resolve) => { self.waiting.set(id, resolve); self.ws.send(JSON.stringify({ id, method: 'Runtime.evaluate', params: { expression: `(${fn})(lifeRequire('electron'), ${JSON.stringify(arg) ?? 'undefined'})`, awaitPromise: true, returnByValue: true } })) })
      if (m.result?.exceptionDetails) throw new Error(m.result.exceptionDetails.exception?.description ?? m.result.exceptionDetails.text)
      return m.result?.result?.value
    } }
    if (!await until(async () => await self.chrome('document.querySelector("#new-tab") !== null && document.querySelector(".tab") !== null').catch(() => false), 60_000, 300)) throw new Error('no window')
    return self
  }

  /** Runs `code` in the browser's own bar. */
  async chrome (code) {
    return await this.app.evaluate(async ({ webContents }, code) => {
      for (const one of webContents.getAllWebContents()) { if (one.isDestroyed() || !await Promise.race([one.executeJavaScript('document.querySelector("#new-tab") !== null').catch(() => false), new Promise((resolve) => setTimeout(resolve, 2000, false))])) continue; globalThis.lifeChrome = one.id; return await one.executeJavaScript(code) }
      throw new Error('no chrome')
    }, code)
  }

  async contents () { return await this.app.evaluate(({ webContents }) => webContents.getAllWebContents().filter((one) => !one.isDestroyed()).map((one) => ({ id: one.id, url: one.getURL() }))) }
  /** A new tab in front with `url`, typed into the bar. */
  async go (url, { ready = true } = {}) {
    const before = (await this.contents()).map(({ id }) => id)
    const tabs = 'document.querySelectorAll(".tab[data-id]").length', count = await this.chrome(tabs)
    await this.chrome('void document.querySelector("#new-tab").click()'); await until(async () => await this.chrome(tabs) > count, 10_000); await sleep(700)
    await this.chrome(`(() => { const bar = document.querySelector('#address'); bar.focus(); bar.value = ${JSON.stringify(url)}; bar.dispatchEvent(new Event('input', { bubbles: true })) })()`)
    await this.app.evaluate(({ webContents }) => { const one = webContents.fromId(globalThis.lifeChrome); one.focus(); for (const type of ['keyDown', 'char', 'keyUp']) one.sendInputEvent({ type, keyCode: type === 'char' ? '\r' : 'Enter' }) })
    const found = await until(async () => (await this.contents()).filter((one) => one.url === url && !before.includes(one.id)).at(-1), 30_000)
    if (!found) throw new Error(`no tab shows ${url}: ${JSON.stringify(await this.contents())}`)
    const tab = new Tab(this, found.id, url); tab.key = await this.chrome('document.querySelector(".tab.active")?.getAttribute("data-id")')
    if (ready) await tab.ready()
    return tab
  }
  async front (key) { await this.chrome(`void document.querySelector('.tab[data-id="${key}"]').click()`); await sleep(300) }
  async window (what) { return await this.app.evaluate(({ BaseWindow }, what) => { const w = BaseWindow.getAllWindows()[0]; return w[what]?.() }, what) }
  processes () { return processesOf(this.pid) }
  async close () { void this.app.evaluate(({ app }) => { app.quit() }).catch(() => {}); await sleep(200)
    // The engine waits at its end for whoever inspects it to go.
    this.ws.close(); await until(() => this.ended, 15_000); if (this.ended === undefined) { this.child.kill('SIGKILL'); await sleep(500); return false } return true }
}

/** A profile with the sites installed, made by the ordinary driver and left for a plain start. */
export async function profileWith (...sites) {
  const b = await Browser.start(); for (const site of sites) await b.install(site)
  await b.go(`https://java-${sites[0]}.orivon.test/`)
  // The launcher takes its profile away when this process ends, so the plain start has a copy.
  const kept = mkdtempSync(join(tmpdir(), 'life-profile-')); await b.close({ keepProfile: true }); cpSync(b.profile, kept, { recursive: true, filter: (from) => !/Singleton/.test(from) })
  return kept
}
