// What a person allows, refuses and takes back, while Java runs: the questions and the key beside the address are the browser's own, pressed as a person presses them.
// Every case prints the words the program and the page were given; java.mdx says which they are.
import { createServer, connect } from 'node:net'
import { cpSync, mkdtempSync, readFileSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { pathToFileURL } from 'node:url'
import { Browser, Tab, finish, open, questions, record, serveFolder, sleep, tabIds, test, until } from './tab.mjs'
const helper = async (path) => await import(pathToFileURL(join(process.env.ORIVON, path)).href)
const { startSocks5Fixture } = await helper('src/broker/route/tests/socks5-fixture.test-helpers.ts')
const { launchWithoutDesktop, proxyEnvironment, startLoggingProxy } = await helper('test/web3/system-proxy-support.ts')
const PORT = 27720, ECHO = 27745
let reached = 0
const echo = createServer((s) => { reached++; s.on('error', () => {}); s.pipe(s) }).listen(ECHO, '127.0.0.1')
let b

/** The tab that shows `origin` once its page is ready; a yes loads it anew, in a view of the site's own. */
async function shown (origin, allowed) {
  await sleep(1000)
  const shows = async () => (await b.app.evaluate(({ webContents }) => webContents.getAllWebContents().map((one) => ({ id: one.id, url: one.getURL() })))).filter(({ url }) => url === `${origin}/`).at(-1)
  const found = await until(async () => { const one = await shows(); if (one === undefined) return undefined; const tab = new Tab(b, one.id, one.url); return await tab.run('globalThis.life !== undefined && globalThis.crossOriginIsolated').catch(() => false) === allowed ? tab : undefined }, 45_000)
  if (found === undefined) throw new Error('the page of the site did not come')
  return found
}

/** The site served on this computer and opened by its address, as a developer or a visitor meets it, and the question answered: `yes`, or the label of a button. */
async function visit (label, name = 'life') {
  const server = await serveFolder({ dir: name.startsWith('/') ? name : join(process.env.SITES, name, 'dist'), withManifest: false })
  void b.go(`${server.origin}/`, { ready: false, beside: true }).catch(() => {})
  const asked = label === 'yes' ? await questions.answerAccepting(b.app, 30_000) : await questions.answerAndRead(b.app, label)
  const tab = await shown(server.origin, label === 'yes')
  tab.key = await b.chrome.evaluate(() => document.querySelector('.tab.active')?.getAttribute('data-id'))
  await tab.ready()
  return { tab, asked, server }
}
/** The key beside the address: its switches, by the words beside each, turned `on` or off, and what it says. */
async function key (press, on) {
  await b.chrome.click('#site-permissions-btn')
  const popup = await until(() => b.app.windows().find((page) => page.url().includes('/site-info/') && !page.isClosed()), 10_000)
  await popup.waitForSelector('.site-header'); await sleep(400)
  const text = await popup.evaluate(() => document.body.innerText)
  const count = press === undefined ? 0 : await popup.locator('.switch').count()
  const pressed = []
  for (let i = 0; i < count; i++) {
    const one = popup.locator('.switch').nth(i)
    const row = await one.evaluate((e) => { let at = e; while (at.parentElement !== null && at.innerText.trim().length < 5) at = at.parentElement; return `${at.innerText} ${e.getAttribute('aria-label') ?? ''}` })
    const lit = await one.evaluate((e) => e.classList.contains('on'))
    if (press.test(row) && lit !== on) { await one.click(); pressed.push(row.replace(/\s+/g, ' ')); await sleep(200); const sure = popup.locator('button.btn-primary:has-text("Confirm")'); if (await sure.count() > 0) await sure.click().catch(() => {}); await sleep(300) }
  }
  const after = popup.isClosed() ? '' : await popup.evaluate(() => document.body.innerText).catch(() => '')
  if (!popup.isClosed()) await b.chrome.click('#site-permissions-btn').catch(() => {})
  return { text, pressed, after }
}
const lineTo = (port) => new Promise((resolve) => { const s = connect(port, '127.0.0.1', () => { resolve(self) }); const self = { said: '', closed: undefined, write: (t) => s.write(t), end: () => s.destroy() }; s.on('data', (d) => { self.said += d }); s.on('error', (e) => { self.closed = e.code }); s.on('close', () => { self.closed ??= 'closed' }) })

if (process.env.ONLY === undefined || !/^proxy|^private|^through|^a site/.test(process.env.ONLY)) {
  b = await Browser.start()
  await test('no to everything: Java is not started, and says why', async () => {
    const { tab, asked, server } = await visit('Close')
    const s = await tab.whole('it', 'Life', ['hello']), viaSpawn = await tab.whole('s', 'Life', ['hello'], { how: 'spawn' })
    await tab.close(); await server.close()
    return { ok: /Java was not started: this site was not allowed what it asks for/.test(s.error ?? '') && /not allowed what it asks/.test(viaSpawn.error ?? ''), asked, said: s.error, events: s.events, code: s.code, viaSpawn: viaSpawn.error }
  })
  await test('yes, and later taken back while a server listens and a client is connected', async () => {
    const { tab, asked, server } = await visit('yes')
    await tab.java('it', 'Life', ['serve', PORT]); await tab.says('it', 'listening')
    const client = await lineTo(PORT); client.write('one\n'); await until(() => client.said.includes('pong one'), 5000)
    const before = { said: client.said }
    const off = await key(/accept connections|listen/i, false); await sleep(3000)
    client.write('two\n'); await sleep(1000)
    const seen = { client: client.said, closed: client.closed, port: await open(PORT), java: await tab.state('it').catch((e) => String(e)) }
    client.end()
    const second = await tab.whole('second', 'Life', ['serve', PORT + 1], {}, 8000).catch((e) => ({ error: String(e) })), reach = await open(PORT + 1)
    const on = await key(/accept connections|listen/i, true); await sleep(1500)
    await tab.reload()
    await tab.java('again', 'Life', ['serve', PORT]); await tab.says('again', 'listening'); const back = await open(PORT)
    await tab.close(); await server.close()
    return { ok: before.said.includes('pong one') && off.pressed.length > 0 && !seen.port && seen.closed !== undefined && back, asked: asked.choices, off, seen, second: [second.out, second.err, second.error], reach, on: on.pressed, back }
  })
  await test('the right to connect taken back while a connection is open', async () => {
    const { tab, server } = await visit('yes')
    await tab.java('it', 'Back', [600, 1, 0, ECHO]); await tab.says('it', '2 s |'); const before = (await tab.state('it')).out
    const off = await key(/connect to/i, false); await sleep(4000)
    const after = (await tab.state('it').catch((e) => ({ out: String(e) }))).out, n = reached
    const fresh = await tab.whole('fresh', 'Back', [3, 1, 0, ECHO]).catch((e) => ({ error: String(e) }))
    await tab.close(); await server.close()
    return { ok: off.pressed.length > 0 && /ping \d+x/.test(before) && /ping none/.test(after.split('\n').slice(-3).join('\n')) && reached === n && /Permission denied/.test(fresh.out ?? ''), pressed: off.pressed, off: off.after, before: before.slice(-260), after: after.slice(-700), fresh: fresh.out?.slice(0, 300), error: fresh.error }
  })
  await test('its files taken back while it runs', async () => {
    const { tab, server } = await visit('yes')
    await tab.java('it', 'Life', ['echo']); await tab.life('write', 'it', 'a\n'); await tab.says('it', 'echo a')
    const off = await key(/files|store/i, false); await sleep(2000)
    const still = await tab.state('it').catch((e) => String(e)), fresh = await tab.whole('fresh', 'Life', ['write', '/x', 16], {}, 30_000).catch((e) => ({ error: String(e) }))
    await tab.close(); await server.close()
    return { ok: off.pressed.length > 0 && fresh.code !== 0, pressed: off.pressed, still, fresh, text: off.text.slice(0, 600) }
  })
  await test('a granted site is not put to sleep behind another tab', async () => {
    const { tab, server } = await visit('yes')
    await tab.java('it', 'Life', ['serve', PORT]); await tab.says('it', 'listening')
    const other = await b.go(`${await b.install('draw')}/`, { beside: true })
    const asleep = await b.app.evaluate(async (_e, ago) => { globalThis.__orivonSleepIgnoreCapture = true; return await globalThis.__orivonSweepNow(ago) }, { [tab.key]: 7_200_000 })
    const up = await open(PORT); await other.close(); await tab.close().catch(() => {}); await server.close()
    return { ok: up, asleep }
  })
  await test('a server with no permission to accept connections, and one on every address', async () => {
    const { tab, server } = await visit('yes'); await b.console(tab)
    const every = await tab.whole('every', 'Life', ['serveall', PORT + 2])
    const off = await key(/accept connections|listen/i, false); await sleep(500)
    const every2 = await tab.whole('every2', 'Life', ['serveall', PORT + 2])
    await tab.java('own', 'Life', ['serve', PORT + 3]); await tab.says('own', 'listening'); const outside = await open(PORT + 3), inside = await tab.whole('in', 'Life', ['dial', '127.0.0.1', PORT + 3])
    const said = await b.said(tab); await tab.close(); await server.close()
    return { ok: off.pressed.length > 0 && !outside, localPermissionOnly: every.out, none: every2.out, outside, inside: inside.out, console: said.map((line) => line.slice(0, 400)) }
  })
  await b.close()
}

await test('a site that asked for no network, and one whose files were switched off in the question', async () => {
  b = await Browser.start()
  const dir = mkdtempSync(join(tmpdir(), 'life-site-')); cpSync(join(process.env.SITES, 'life/dist'), dir, { recursive: true })
  const file = join(dir, '.well-known/orivon.json'), manifest = JSON.parse(readFileSync(file, 'utf8')); manifest.capabilities.net = {}; delete manifest.capabilities.net; writeFileSync(file, JSON.stringify(manifest))
  const { tab, server } = await visit('yes', dir), said = {}
  for (const [name, ...args] of [['every address', 'serveall', PORT], ['dial', 'dial', '127.0.0.1', ECHO], ['write', 'write', '/x', 2]]) { const s = await tab.whole(name, 'Life', args); said[name] = s.out + s.err }
  await tab.java('own', 'Life', ['serve', PORT]); await tab.says('own', 'listening'); said['127.0.0.1, seen from outside'] = await open(PORT)
  await tab.close(); await server.close()
  // The question with one row off.
  const again = await serveFolder({ dir: join(process.env.SITES, 'life/dist'), withManifest: false })
  void b.go(`${again.origin}/`, { ready: false, beside: true }).catch(() => {})
  const page = await questions.waitQuestion(b.app, 30_000), rows = await questions.readSwitches(page), fs = rows.find(({ capability }) => /^fs/.test(capability))
  await page.waitForSelector('.q:not(.arming)'); for (const { capability } of rows) if (capability !== fs.capability) for (let tries = 0; tries < 5; tries++) { if (await questions.switchRow(page, capability).then(() => true, () => false)) break }
  await page.waitForSelector('.q:not(.arming)'); const { buttons } = await questions.readQuestion(page); said.buttons = buttons; said.switches = await questions.readSwitches(page); await questions.pressLabelled(page, 'Close')
  const part = await shown(again.origin, true); const s = await part.whole('it', 'Life', ['hello'])
  said['no files'] = { out: s.out, err: s.err, error: s.error, code: s.code }
  await b.close(); await again.close()
  return { ok: /Java was not started|file/.test(`${s.error} ${s.err}`), rows, said }
})
await test('private window: Java runs, and its files are gone with it', async () => {
  b = await Browser.start({ args: ['--orivon-private'] })
  const { tab, asked, server } = await visit('yes')
  const s = await tab.whole('it', 'Life', ['write', '/private', 32]), c = await tab.whole('c', 'Life', ['check', '/private'])
  const estimate = await tab.life('estimate'); await tab.java('srv', 'Life', ['serve', PORT]); await tab.says('srv', 'listening'); const up = await open(PORT)
  await b.close(); await server.close()
  return { ok: s.code === 0 && /blocks right 32, wrong 0/.test(c.out) && up, asked: asked.choices, s: s.out, err: s.err, c: c.out, estimate, up }
})
await test('proxy of the system: what a program may dial and serve', async () => {
  const proxy = await startLoggingProxy()
  b = await launchWithoutDesktop(async () => await Browser.start({ env: proxyEnvironment(proxy.url) }))
  const { tab, server } = await visit('yes'); const n = reached
  const dial = await tab.whole('dial', 'Back', [3, 1, 0, ECHO]); await tab.java('srv', 'Life', ['serve', PORT]); await tab.says('srv', 'listening'); const up = await open(PORT), srv = await tab.state('srv')
  await b.close(); await server.close(); await proxy.close()
  return { ok: up && reached > n, dial: dial.out.slice(0, 500), srv: srv.out, up, reached: reached - n, seen: proxy.seen.slice(0, 5) }
})
await test('through a tunnel: a public address is dialled by the proxy', async () => {
  const socks = await startSocks5Fixture({ preferAuth: true, names: { '93.184.215.14:27745': { host: '127.0.0.1', port: ECHO } } })
  b = await Browser.start({ seedProfile: async (dir) => { writeFileSync(join(dir, 'settings.json'), JSON.stringify({ version: 2, values: { 'network.route.proxy': `127.0.0.1:${String(socks.port)}` } })) } })
  const dir = mkdtempSync(join(tmpdir(), 'life-site-')); cpSync(join(process.env.SITES, 'life/dist'), dir, { recursive: true })
  const file = join(dir, '.well-known/orivon.json'), manifest = JSON.parse(readFileSync(file, 'utf8')); manifest.capabilities.net.tcp.connect.push('93.184.215.14:27745'); writeFileSync(file, JSON.stringify(manifest))
  const origin = await b.install('life', 'https://java-tunnel.orivon.test', dir), tab = await b.go(`${origin}/`)
  const before = reached
  await tab.java('old', 'Life', ['serve', PORT]); await tab.says('old', 'listening')
  await b.chrome.click('#tunnel-btn'); const popup = await until(() => b.app.windows().find((page) => page.url().includes('/site-info/') && !page.isClosed()), 10_000)
  await popup.waitForSelector('#tunnel-switch-socks5'); await popup.click('#tunnel-switch-socks5')
  const on = await until(async () => await b.chrome.getAttribute('#tunnel-btn', 'data-tunnel') === 'on', 30_000); await sleep(3000)
  const shows = await until(async () => { const one = (await b.app.evaluate(({ webContents }) => webContents.getAllWebContents().map((one) => ({ id: one.id, url: one.getURL() })))).filter(({ url }) => url === `${origin}/`).at(-1); if (one === undefined) return undefined; const now = new Tab(b, one.id, one.url); return await now.run('globalThis.life !== undefined').catch(() => false) ? now : undefined }, 30_000)
  const through = await shows.whole('through', 'Life', ['dial', '93.184.215.14', ECHO]), own = await shows.whole('own', 'Life', ['dial', '127.0.0.1', ECHO])
  await shows.java('srv', 'Life', ['serve', PORT]); await shows.says('srv', 'listening'); const up = await open(PORT), srv = await shows.state('srv'), child = await shows.whole('child', 'Life', ['second', 'dial', '93.184.215.14', ECHO])
  await b.close(); await socks.close()
  return { ok: through.out === 'answered hello\n' && /second: answered hello/.test(child.out) && reached > before, on, through: through.out, own: own.out, srv: srv.out, up, child: child.out, asked: socks.requests.map(({ destination, port }) => `${destination}:${port}`) }
})
echo.close(); finish(); process.exit(0)
