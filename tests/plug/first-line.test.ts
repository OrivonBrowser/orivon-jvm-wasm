// How long a visitor waits for the first line of a console site, and what the tab's process holds: FIRST_SITE names the built folder, FIRST_TEXT
// text of that line. The page is loaded FIRST_TIMES (5) times: the first is the visit in which the site is allowed what it asks.
// Copy it into the browser's test/node-runtime/ and run it through scripts/run/run-headless.mjs and vitest.e2e.config.ts.
import { afterAll, beforeAll, describe, it } from 'vitest'
import type { ElectronApplication, Page } from 'playwright'
import { serveFolder, type SiteServer } from '../app-loading/built-site-support.js'
import { closeElectronApp } from '../support/e2e-helpers.js'
import { launchShell, visit } from '../support/qa-helpers.js'
import { answerAccepting, stubNativeDialogs } from '../support/question-support.js'
import { findViewShowing, waitFor } from '../support/smoke-helpers.mjs'

const FOLDER = process.env['FIRST_SITE']
const TEXT = process.env['FIRST_TEXT'] ?? ''
let app: ElectronApplication
let chrome: Page
let server: SiteServer

describe.skipIf(FOLDER === undefined)('the first line', () => {
  beforeAll(async () => { ({ app, chrome } = await launchShell({ env: { ORIVON_DEV_ORIGINS: '0' } })); await stubNativeDialogs(app) }, 120_000)
  afterAll(async () => { await closeElectronApp(app); await server.close() }, 60_000)
  it('comes', async () => {
    server = await serveFolder({ dir: FOLDER as string, withManifest: false })
    const at = (): Page | undefined => findViewShowing(app, chrome, `${server.origin}/`) as unknown as Page | undefined
    // From the page's own beginning to the line: the person's answer is not in it.
    const line = async (): Promise<number> => {
      let since = 0
      await waitFor(async () => {
        const seen = await at()?.evaluate((text) => (document.querySelector('#output')?.textContent ?? '').includes(text) ? performance.now() : 0, TEXT).catch(() => 0)
        since = seen ?? 0
        return since > 0
      }, 120_000, 20)
      return Math.round(since)
    }
    const held = async (): Promise<number[]> => await app.evaluate(({ app }) => app.getAppMetrics().filter((m) => m.type === 'Tab').map((m) => Math.round(m.memory.workingSetSize / 1024)))
    void visit(app, chrome, `${server.origin}/`).catch(() => {})
    await answerAccepting(app, 30_000)
    for (let n = 1; n <= Number(process.env['FIRST_TIMES'] ?? 5); n++) {
      console.log(`FIRST ${n} line ${await line()} ms, tabs hold ${JSON.stringify(await held())} MB`)
      await new Promise((done) => setTimeout(done, 1500))
      await at()?.reload().catch(() => {})
    }
  }, 600_000)
})
