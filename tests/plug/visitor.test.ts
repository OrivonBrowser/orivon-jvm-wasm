// What a visitor meets on a slow or broken network, for one to read what it prints. PLUG_SITE: a built site folder.
// Copy it into the browser's test/node-runtime/ and run it through scripts/run/run-headless.mjs and vitest.e2e.config.ts. PLUG_PICTURES: a folder for its screenshots.
import { tmpdir } from 'node:os'
import { afterAll, beforeAll, describe, expect, it } from 'vitest'
import { createServer, type Server } from 'node:http'
import { readFileSync, statSync } from 'node:fs'
import { extname, join } from 'node:path'
import type { ElectronApplication, Page } from 'playwright'
import { closeElectronApp } from '../support/e2e-helpers.js'
import { launchShell, visit } from '../support/qa-helpers.js'
import { answerAccepting, stubNativeDialogs } from '../support/question-support.js'
import { findViewShowing, waitFor } from '../support/smoke-helpers.mjs'

const SITE = process.env['PLUG_SITE'] as string
const TYPES: Record<string, string> = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json', '.wasm': 'application/wasm' }
const PICTURES = process.env['PLUG_PICTURES'] ?? tmpdir()
let app: ElectronApplication
let chrome: Page
const servers: Server[] = []
const how = { rate: 0, cut: '', cutLeft: 0 }
const asked: string[] = []

async function serve (): Promise<{ origin: string, server: Server }> {
  const server = createServer((req, res) => {
    const path = decodeURIComponent(new URL(req.url ?? '/', 'http://x').pathname)
    let file = join(SITE, path === '/' ? 'index.html' : path)
    let bytes: Buffer
    try { statSync(file); bytes = readFileSync(file) } catch { res.writeHead(404).end('no'); return }
    asked.push(path); if (/wasm|modules/.test(path)) console.log('LOOK GET ' + path)
    res.writeHead(200, { 'content-type': TYPES[extname(file)] ?? 'application/octet-stream', 'content-length': bytes.length, 'cache-control': 'no-store' })
    if (how.cut !== '' && path.endsWith(how.cut) && how.cutLeft > 0) { how.cutLeft--; console.log('LOOK CUT ' + path); res.write(bytes.subarray(0, 100_000), () => { setTimeout(() => res.destroy(), 100) }); return }
    if (how.rate === 0) { res.end(bytes); return }
    const chunk = Math.max(1, Math.floor(how.rate / 20))
    let at = 0
    const send = (): void => { if (res.destroyed) return; res.write(bytes.subarray(at, at + chunk)); at += chunk; if (at < bytes.length) setTimeout(send, 50); else res.end() }
    send()
  })
  servers.push(server)
  await new Promise<void>((done) => server.listen(0, '127.0.0.1', done))
  return { origin: `http://127.0.0.1:${String((server.address() as { port: number }).port)}`, server }
}
const viewAt = (origin: string): Page | undefined => findViewShowing(app, chrome, `${origin}/`) as unknown as Page | undefined
const look = async (origin: string, label: string): Promise<void> => {
  const view = viewAt(origin)
  const text = view === undefined ? '(no view)' : await view.evaluate(() => `${document.querySelector('#status')?.textContent} | output: ${(document.querySelector('#output')?.textContent ?? '').slice(0, 200)} | body: ${document.body?.innerText.slice(0, 200)}`).catch((e: Error) => e.message)
  console.log(`LOOK ${label}: ${JSON.stringify(text)}`)
}
async function open (origin: string): Promise<Page> {
  void visit(app, chrome, `${origin}/`).catch(() => {})
  await answerAccepting(app, 30_000)
  await waitFor(async () => { const v = viewAt(origin); return v !== undefined && await v.evaluate(() => !/\[native code\]/.test(String(globalThis.fetch))).catch(() => false) }, 60_000)
  return viewAt(origin) as Page
}
const sleep = async (ms: number): Promise<void> => await new Promise((r) => setTimeout(r, ms))
const ended = async (origin: string, ms: number): Promise<boolean> => await waitFor(async () => { const v = viewAt(origin); return v !== undefined && await v.evaluate(() => /ended|could not|not started/i.test(document.querySelector('#status')?.textContent ?? '')).catch(() => false) }, ms)

describe('a visitor', () => {
  beforeAll(async () => { ({ app, chrome } = await launchShell({ env: { ORIVON_DEV_ORIGINS: '0' } })); await stubNativeDialogs(app) }, 120_000)
  afterAll(async () => { await closeElectronApp(app); for (const s of servers) s.close() }, 60_000)

  it('1 Mbit/s: what stands while Java loads', async () => {
    how.rate = 125_000
    const { origin } = await serve()
    await open(origin)
    for (const at of [3, 12]) { await sleep((at === 3 ? 3 : 9) * 1000); await look(origin, `slow ${at}s`) }
    await (viewAt(origin) as Page).screenshot({ path: `${PICTURES}/slow.png` })
    how.rate = 0
  }, 600_000)

  it('a download cut off part way, then loaded again', async () => {
    how.cut = 'java.wasm'; how.cutLeft = 1
    const { origin } = await serve()
    const view = await open(origin)
    await ended(origin, 90_000); await look(origin, 'cut')
    await view.reload(); await ended(origin, 90_000); await look(origin, 'cut, loaded again')
    how.cut = 'modules'; how.cutLeft = 1
    await view.reload(); await ended(origin, 90_000); await look(origin, 'cut modules')
    await view.reload(); await ended(origin, 90_000); await look(origin, 'cut modules, again')
    how.cut = ''
  }, 600_000)

  it('a second visit, offline', async () => {
    const { origin, server } = await serve()
    const view = await open(origin)
    await ended(origin, 90_000); await look(origin, 'first visit')
    await sleep(5000)
    server.close(); server.closeAllConnections()
    await view.reload().catch((e: Error) => console.log(`LOOK reload: ${e.message}`))
    await sleep(20_000); await look(origin, 'offline reload')
    await view.screenshot({ path: `${PICTURES}/offline.png` }).catch(() => {})
    void visit(app, chrome, `${origin}/`).catch(() => {})
    await sleep(15_000); await look(origin, 'offline typed again')
    expect(asked.length).toBeGreaterThan(0)
  }, 600_000)
})
