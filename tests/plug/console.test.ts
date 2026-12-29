// A console page with 10 MB of output, input, errors and a phone's size, for one to read what it prints. PLUG_SITE: a built site folder.
// Copy it into the browser's test/node-runtime/ and run it through scripts/run/run-headless.mjs and vitest.e2e.config.ts. PLUG_PICTURES: a folder for its screenshots.
import { tmpdir } from 'node:os'
import { afterAll, beforeAll, describe, expect, it } from 'vitest'
import type { ElectronApplication, Page } from 'playwright'
import { serveFolder, type SiteServer } from '../app-loading/built-site-support.js'
import { closeElectronApp } from '../support/e2e-helpers.js'
import { launchShell, visit } from '../support/qa-helpers.js'
import { answerAccepting, stubNativeDialogs } from '../support/question-support.js'
import { findViewShowing, waitFor } from '../support/smoke-helpers.mjs'

const PICTURES = process.env['PLUG_PICTURES'] ?? tmpdir()
let app: ElectronApplication
let chrome: Page
let server: SiteServer
let view: Page
const sleep = async (ms: number): Promise<void> => await new Promise((r) => setTimeout(r, ms))
const read = async (): Promise<string> => await view.evaluate(() => { const o = document.querySelector('#output') as HTMLElement; return JSON.stringify({ status: document.querySelector('#status')?.textContent, len: o.textContent?.length, spans: o.children.length, head: o.textContent?.slice(0, 200), tail: o.textContent?.slice(-300), scroll: [Math.round(o.scrollTop + o.clientHeight), o.scrollHeight] }) })
const type = async (line: string): Promise<void> => { await view.fill('#line', line); await view.press('#line', 'Enter') }
const has = async (part: string | RegExp, ms = 120_000): Promise<boolean> => await waitFor(async () => await view.evaluate((p) => (document.querySelector('#output')?.textContent ?? '').includes(p) || (document.querySelector('#status')?.textContent ?? '').includes(p), part as string).catch(() => false), ms)

async function open (): Promise<void> {
  server = await serveFolder({ dir: process.env['PLUG_SITE'] as string, withManifest: false })
  const origin = server.origin
  void visit(app, chrome, `${origin}/`).catch(() => {})
  await answerAccepting(app, 30_000)
  const at = (): Page | undefined => findViewShowing(app, chrome, `${origin}/`) as unknown as Page | undefined
  await waitFor(async () => { const v = at(); return v !== undefined && await v.evaluate(() => !/\[native code\]/.test(String(globalThis.fetch))).catch(() => false) }, 60_000)
  view = at() as Page
}

describe('a console page', () => {
  beforeAll(async () => { ({ app, chrome } = await launchShell({ env: { ORIVON_DEV_ORIGINS: '0' } })); await stubNativeDialogs(app) }, 120_000)
  afterAll(async () => { await closeElectronApp(app); await server.close() }, 60_000)

  it('10 MB of output, colours, input', async () => {
    await open()
    await has('red'); console.log(`LOOK start: ${await read()}`)
    const began = Date.now()
    expect(await has('FLOOD DONE', 600_000)).toBe(true)
    console.log(`LOOK flood (${Date.now() - began} ms): ${await read()}`)
    await type('héllo wörld'); await has('you: héllo'); console.log(`LOOK typed: ${await read()}`)
    await view.screenshot({ path: `${PICTURES}/console-wide.png` })
    const cdp = await view.context().newCDPSession(view).catch(() => undefined)
    await app.evaluate(({ BrowserWindow }) => { BrowserWindow.getAllWindows()[0]?.setSize(380, 640) })
    await cdp?.send('Emulation.setDeviceMetricsOverride', { width: 360, height: 640, deviceScaleFactor: 2, mobile: true })
    await sleep(2000)
    console.log(`LOOK phone: ${await view.evaluate(() => JSON.stringify({ w: innerWidth, sw: document.documentElement.scrollWidth, sh: document.documentElement.scrollHeight, h: innerHeight, input: (() => { const r = document.querySelector('#line')!.getBoundingClientRect(); return [Math.round(r.x), Math.round(r.y), Math.round(r.width), Math.round(r.height)] })() }))}`)
    await view.screenshot({ path: `${PICTURES}/console-phone.png` })
    await type('boom'); await has('Java ended'); console.log(`LOOK boom: ${await read()}`)
    console.log(`LOOK input disabled: ${await view.evaluate(() => (document.querySelector('#line') as HTMLInputElement).disabled)}`)
    await view.screenshot({ path: `${PICTURES}/console-failed.png` })
    for (const line of ['oom', 'quit']) {
      await view.reload(); await has('FLOOD DONE', 600_000); await type(line); await has('ended with', 120_000)
      console.log(`LOOK ${line}: ${await read()}`)
    }
    await view.reload(); await has('FLOOD DONE', 600_000); await view.press('#line', 'Control+d'); await has('eof'); console.log(`LOOK ctrl-d: ${await read()}`)
  }, 900_000)
})
