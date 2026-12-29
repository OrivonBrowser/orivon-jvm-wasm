// released.mjs <orivon binary> <plan.json>: a released Orivon (an AppImage unpacked with --appimage-extract, its chrome-sandbox
// root's and 4755), opened with a debugging port, for the sites the browser's own tests cannot reach without its source.
// Each step's folder is served on loopback and opened, the question is answered with its own button (pressed twice, as a
// high-risk row asks), and the page's status and output are printed. A plan is
// [{ "name", "folder", "until", "ms"?, "then"?: [{ "line" | "click" | "run": [...], "until" }] }].
// Run as a user that is not root, under xvfb-run; PLAYWRIGHT names the playwright package.
import { spawn } from 'node:child_process'
import { createServer } from 'node:http'
import { readFileSync, statSync, createReadStream } from 'node:fs'
import { join, extname, normalize } from 'node:path'
const { chromium } = await import(`${process.env.PLAYWRIGHT ?? 'playwright'}/index.mjs`)
const [binary, planFile] = process.argv.slice(2)
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json', '.wasm': 'application/wasm' }
const serve = (dir) => new Promise((done) => {
  const server = createServer((req, res) => {
    let p = normalize(decodeURIComponent(new URL(req.url, 'http://x').pathname)); if (p.endsWith('/')) p += 'index.html'
    const file = join(dir, p)
    try { const s = statSync(file); res.writeHead(200, { 'content-type': TYPES[extname(file)] ?? 'application/octet-stream', 'content-length': s.size }); createReadStream(file).pipe(res) } catch { res.writeHead(404); res.end() }
  }).listen(0, '127.0.0.1', () => done(server))
})
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
// A page of the browser's own may never answer: no wait on one is without an end.
const soon = (p, ms = 8000) => Promise.race([p, sleep(ms).then(() => { throw new Error('late') })])

async function answer (page) {
  const button = '.q:not(.arming) .btn-row .btn[data-button="0"]'
  await page.locator('.q .q-message').first().hover({ timeout: 3000 })
  await page.locator(button).click({ timeout: 3000 })
  await sleep(700)
  await page.locator(button).click({ timeout: 3000 })
}

for (const step of JSON.parse(readFileSync(planFile, 'utf8'))) {
  const server = await serve(step.folder); const origin = `http://127.0.0.1:${server.address().port}`
  const port = 9300 + Math.floor(Math.random() * 500)
  const app = spawn(binary, [`--remote-debugging-port=${port}`, `--user-data-dir=/tmp/orivon-released-${port}`, '--no-first-run', `${origin}/`], { stdio: ['ignore', 'pipe', 'pipe'] })
  let log = ''; app.stdout.on('data', (d) => { log += d }); app.stderr.on('data', (d) => { log += d })
  const began = Date.now(); let browser
  for (let i = 0; i < 100 && !browser; i++) { await sleep(500); browser = await chromium.connectOverCDP(`http://127.0.0.1:${port}`, { timeout: 15000 }).catch(() => undefined) }
  if (!browser) { console.log(`RESULT ${step.name}: no browser\n${log.slice(-2000)}`); app.kill(); server.close(); continue }
  let text = '', asked = '', seen = false, done = 0, until = step.until
  while (Date.now() - began < (step.ms ?? 180000)) {
    const pages = browser.contexts().flatMap((c) => c.pages())
    for (const page of pages) {
      if (/^(chrome-extension|https:)/.test(page.url())) continue
      const body = await soon(page.evaluate(() => document.body?.innerText ?? '')).catch(() => '')
      if (/wants to:/.test(body) && /Grant all/.test(body)) { asked = body.slice(0, 400); await answer(page).catch(() => {}) }
      if (page.url().startsWith(origin)) text = await soon(page.evaluate(() => globalThis.stateOf ? `${(() => { try { return JSON.stringify(globalThis.stateOf('a')) } catch { return document.querySelector('#ready')?.textContent } })()}` : `${document.querySelector('#status')?.textContent ?? ''}\n---\n${(document.querySelector('#output') ?? document.body).textContent ?? ''}`)).catch(() => text)
    }
    const view = pages.find((p) => p.url().startsWith(origin))
    if (view && text.includes(until)) {
      const next = (step.then ?? [])[done++]
      if (next === undefined) { seen = true; break }
      if (next.line !== undefined) { await view.fill('#line', next.line); await view.press('#line', 'Enter') }
      if (next.click) { const box = await view.locator('#show canvas').first().boundingBox(); await view.mouse.click(box.x + box.width / 2, box.y + box.height / 2) }
      if (next.run) await view.evaluate((a) => globalThis.run(...a), next.run)
      until = next.until
      continue
    }
    await sleep(2000)
  }
  console.log(`ASKED ${step.name}: ${asked.replace(/\n+/g, ' | ')}`)
  console.log(`RESULT ${step.name} ${seen ? 'seen' : 'NOT SEEN'} ${Date.now() - began}ms\n${text.slice(-2000)}`)
  if (!seen) console.log(`pages: ${browser.contexts().flatMap((c) => c.pages()).map((p) => p.url()).join(' ')}\n${log.slice(-1500)}`)
  await browser.close().catch(() => {}); app.kill('SIGTERM'); await sleep(3000); app.kill('SIGKILL'); server.close()
}
