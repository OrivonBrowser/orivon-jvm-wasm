// Opens the built site of starts/ and writes what each of its cases answered to PLUG_OUT; starts/diff.py holds that to Node's. PLUG_STEPS names a JSON file:
// { "folder": the built site, "only"?: a pattern of the names of cases }.
// Copy it into the browser's test/node-runtime/ and run it through scripts/run/run-headless.mjs and vitest.e2e.config.ts.
import { afterAll, beforeAll, describe, expect, it } from 'vitest'
import { readFileSync, writeFileSync } from 'node:fs'
import type { ElectronApplication, Page } from 'playwright'
import { serveFolder, type SiteServer } from '../app-loading/built-site-support.js'
import { closeElectronApp } from '../support/e2e-helpers.js'
import { launchShell, visit } from '../support/qa-helpers.js'
import { answerAccepting, stubNativeDialogs } from '../support/question-support.js'
import { findViewShowing, waitFor } from '../support/smoke-helpers.mjs'

const OUT = process.env['PLUG_OUT'] as string
let app: ElectronApplication
let chrome: Page
const servers: SiteServer[] = []

async function open (folder: string): Promise<{ view: Page, asked: unknown, said: string[] }> {
  const server = await serveFolder({ dir: folder, withManifest: false })
  servers.push(server)
  const origin = server.origin
  void visit(app, chrome, `${origin}/`).catch(() => {})
  const asked = await answerAccepting(app, 30_000)
  const viewAt = (): Page | undefined => findViewShowing(app, chrome, `${origin}/`) as unknown as Page | undefined
  await waitFor(async () => { const v = viewAt(); return v !== undefined && await v.evaluate(() => !/\[native code\]/.test(String(globalThis.fetch))).catch(() => false) }, 30_000)
  const view = viewAt() as Page
  const said: string[] = []
  view.on('console', (m) => { said.push(`${m.type()}: ${m.text().slice(0, 300)}`) })
  view.on('pageerror', (e) => { said.push(`pageerror: ${e.message}`) })
  await view.reload()
  return { view, asked, said }
}

describe('ways to start Java', () => {
  beforeAll(async () => { ({ app, chrome } = await launchShell({ env: { ORIVON_DEV_ORIGINS: '0' } })); await stubNativeDialogs(app) }, 120_000)
  afterAll(async () => { await closeElectronApp(app); for (const s of servers) await s.close() }, 60_000)
  it('runs the steps', async () => {
    const plan = JSON.parse(readFileSync(process.env['PLUG_STEPS'] as string, 'utf8')) as { folder: string, only?: string, names?: string[] }
    const { view, asked, said } = await open(plan.folder)
    await waitFor(async () => (await view.evaluate(() => document.getElementById('ready')?.textContent)) === 'Ready', 120_000)
    let names = await view.evaluate(() => (globalThis as any).names() as string[])
    if (plan.only !== undefined) names = names.filter((n) => new RegExp(plan.only as string).test(n))
    const results: Record<string, unknown> = {}
    for (const name of names) {
      const began = Date.now()
      await view.evaluate((n) => { (globalThis as any).runCase(n) }, name)
      let got: unknown
      await waitFor(async () => { got = await view.evaluate((n) => (globalThis as any).resultOf(n), name).catch((e: Error) => ({ page: e.message })); return got !== undefined }, 600_000)
      results[name] = got ?? { result: 'no result in 600 s' }
      console.log(`CASE ${name} ${Date.now() - began}ms ${JSON.stringify(got).slice(0, 300)}`)
      writeFileSync(OUT, JSON.stringify({ asked, results, said }, null, 1))
    }
    expect(Object.keys(results).length).toBeGreaterThan(0)
  }, 3_000_000)
})
