// Back, forward and links, in a browser started plainly (Playwright's has no cache of pages gone back to): whether the program ends with its page, what the page finds when it is come back to,
// and that closing the browser ends all of it.
import { readFileSync } from 'node:fs'
import { connect } from 'node:net'
import { finish, open, quiet, sleep, test, until } from './tab.mjs'
import { Raw, profileWith } from './raw.mjs'
const b = await Raw.start(await profileWith('life'))
await b.go('about:blank', { ready: false }).catch(() => {})
const url = 'https://java-life.orivon.test/', port = 27715
const tab = await b.go(url)
const history = async (what) => { await b.app.evaluate(({ webContents }, [id, what]) => { webContents.fromId(id).navigationHistory[what]() }, [tab.id, what]) }
const at = async (part) => await until(async () => await tab.run(`location.pathname.endsWith(${JSON.stringify(part)}) && document.readyState === 'complete'`).catch(() => false), 30_000)
for (const kind of ['serve', 'loop', 'second']) {
  await test(`a link to another page, back and forward: ${kind}`, async () => {
    await tab.java('it', 'Life', kind === 'serve' ? ['serve', port] : kind === 'loop' ? ['hung', 'loop'] : ['second', 'serve', port]); await tab.says('it', kind === 'loop' ? 'hanging' : 'listening')
    const before = await tab.run('(globalThis.marked = performance.timeOrigin)'), pid = await tab.pid()
    await tab.click('away'); const there = await at('other.html')
    await sleep(3000); const portAway = kind === 'loop' ? 'none' : await open(port), restless = await quiet(pid)
    await history('goBack'); const back = await at('/'); await tab.ready(); const kept = await tab.run('globalThis.marked') === before
    const state = await tab.state('it'), portBack = kind === 'loop' ? 'none' : await open(port)
    const fresh = await tab.whole('fresh', 'Life', ['hello'])
    await tab.java('srv', 'Life', ['serve', port]); await tab.says('srv', 'listening'); const again = await open(port)
    await history('goForward'); await at('other.html'); await sleep(2500); const portForward = await open(port); await history('goBack'); await at('/'); await tab.ready()
    return { ok: there && back && restless < 4000 && portForward === false && fresh.out === 'hello\n' && again, portAway, restless, keptByTheCache: kept, state, portBack, portForward }
  })
}
await test('the browser closed while programs serve and compute: nothing is left', async () => {
  await tab.java('s', 'Life', ['serve', port]); await tab.java('l', 'Life', ['hung', 'threads']); await tab.says('s', 'listening'); await tab.says('l', 'hanging')
  const client = connect(port, '127.0.0.1'); let closed; client.on('error', (e) => { closed = e.code }); client.on('close', () => { closed ??= 'closed' }); await sleep(1000)
  const pids = b.processes().map(({ pid }) => pid), began = Date.now(), quit = await b.close(), took = Date.now() - began; await sleep(500)
  // An ended process nobody has waited for yet (a zombie) is not left running.
  const left = pids.filter((pid) => { try { const stat = readFileSync(`/proc/${pid}/stat`, 'utf8'); return stat[stat.lastIndexOf(')') + 2] !== 'Z' } catch { return false } })
  return { ok: quit && left.length === 0 && closed !== undefined && !(await open(port)), took, left, closed }
})
finish(); process.exit(0)
