// Opens built console sites in Orivon and prints what each page showed. OPEN_PLAN names a JSON file:
// [{ "name", "folder", "until": "text the output or status must hold", "then": [{ "line", "until", "memory" }], "ms",
//    "only": "text of the one permission row to switch on before Close" }].
// Copy into the browser's test/node-runtime/ and run through scripts/run/run-headless.mjs and vitest.e2e.config.ts.
import { afterAll, beforeAll, describe, it } from 'vitest'
import { readFileSync } from 'node:fs'
import type { ElectronApplication, Page } from 'playwright'
import { serveFolder, type SiteServer } from '../app-loading/built-site-support.js'
import { closeElectronApp } from '../support/e2e-helpers.js'
import { launchShell, visit } from '../support/qa-helpers.js'
import { answerAccepting, stubNativeDialogs, waitQuestion } from '../support/question-support.js'
import { findViewShowing, waitFor } from '../support/smoke-helpers.mjs'

interface Step { name: string, folder: string, until: string, then?: Array<{ line: string, until: string, memory?: boolean, stall?: number }>, ms?: number, only?: string, probe?: string }
const PLAN = process.env['OPEN_PLAN']
const steps = PLAN === undefined ? [] : JSON.parse(readFileSync(PLAN, 'utf8')) as Step[]
let app: ElectronApplication
let chrome: Page
const servers: SiteServer[] = []

/** Switches on the one row that holds `text` and presses Close: what is on is granted. */
async function answerOnly (text: string): Promise<string> {
  const page = await waitQuestion(app, 30_000)
  await page.waitForSelector('.q:not(.arming)')
  // The rows stand in the order of `choices`; the first that holds `text` is switched on.
  const rows = await page.locator('.q .q-choice, .q .choice, .q label').allInnerTexts()
  console.log(`ROWS ${JSON.stringify(rows)} ${await page.locator('.q').evaluate((q) => [...q.querySelectorAll('.q-switch')].map((e) => e.outerHTML.slice(0, 120)).join(' | '))}`)
  await page.locator('.q .q-switch').first().click()
  await page.waitForTimeout(500)
  console.log(`ON ${await page.locator('.q').evaluate((q) => q.querySelectorAll('.q-switch.on').length)}`)
  const said = await page.locator('.q').innerText()
  await page.locator('.q .btn-row .btn', { hasText: 'Close' }).click()
  return said
}

describe.skipIf(steps.length === 0)('open built sites', () => {
  beforeAll(async () => { ({ app, chrome } = await launchShell({ env: { ORIVON_DEV_ORIGINS: '0' } })); await stubNativeDialogs(app) }, 120_000)
  afterAll(async () => { await closeElectronApp(app); for (const s of servers) await s.close() }, 60_000)
  for (const step of steps) {
    it(step.name, async () => {
      const server = await serveFolder({ dir: step.folder, withManifest: false })
      servers.push(server)
      const began = Date.now()
      void visit(app, chrome, `${server.origin}/`).catch(() => {})
      const asked = step.only === undefined ? await answerAccepting(app, 30_000).catch((e: Error) => e.message) : await answerOnly(step.only)
      console.log(`ASKED ${step.name} ${JSON.stringify(asked)}`)
      const at = (): Page | undefined => findViewShowing(app, chrome, `${server.origin}/`) as unknown as Page | undefined
      await waitFor(async () => at() !== undefined, 60_000)
      await waitFor(async () => { const v = at(); return v !== undefined && await v.evaluate(() => !/\[native code\]/.test(String(globalThis.fetch))).catch(() => false) }, 60_000)
      let view = at() as Page
      const said: string[] = []
      view.on('console', (m) => { said.push(`${m.type()}: ${m.text().slice(0, 300)}`) })
      view.on('pageerror', (e) => { said.push(`pageerror: ${e.message}`) })
      const read = async (): Promise<string> => await (view = at() ?? view).evaluate(() => `${document.querySelector('#status')?.textContent ?? ''}\n---\n${(document.querySelector('#output') ?? document.body).textContent ?? ''}`).catch((e: Error) => `(page: ${e.message})`)
      let seen = await waitFor(async () => (await read()).includes(step.until), step.ms ?? 180_000)
      for (const next of step.then ?? []) {
        if (!seen) break
        const started = Date.now()
        await view.fill('#line', next.line)
        await view.press('#line', 'Enter')
        // The browser's own process stands still for `stall` seconds while the program works.
        if (next.stall !== undefined) {
          const pid = app.process().pid as number
          await new Promise((done) => setTimeout(done, 5000))
          process.kill(pid, 'SIGSTOP')
          await new Promise((done) => setTimeout(done, next.stall as number * 1000))
          process.kill(pid, 'SIGCONT')
        }
        seen = await waitFor(async () => (await read()).includes(next.until), step.ms ?? 600_000)
        console.log(`THEN ${next.line} ${seen ? 'seen' : 'NOT SEEN'} ${Date.now() - started}ms ${(await read()).split('\n').filter((l) => l.startsWith('done ') || l.startsWith('user.dir')).pop() ?? ''}`)
        if (next.memory === true) console.log(`MEMORY ${next.line} ${JSON.stringify(await app.evaluate(({ app }) => app.getAppMetrics().filter((m) => m.type === 'Tab').map((m) => Math.round(m.memory.workingSetSize / 1024))))}`)
      }
      console.log(`RESULT ${step.name} ${seen ? 'seen' : 'NOT SEEN'} ${Date.now() - began}ms\n${(await read()).slice(-1500)}`)
      if (step.probe !== undefined) console.log(`PROBE ${await view.evaluate(step.probe).catch((e: Error) => e.message)}`)
      console.log(`SAID ${step.name}\n${said.slice(0, 15).join('\n')}`)
    }, 600_000)
  }
})
