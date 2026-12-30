// 2-back.mjs [minutes in the back]: a program of a tab nobody looks at. Two tabs, one a program with sockets and timers (Back), one with a window as well (Draw), in a browser started plainly.
// Each phase has a line of the program for each 30 s (how late sleeps and rates are, in ms) and the answers a client outside the browser got from its server.
import { readFileSync, writeFileSync } from 'node:fs'
import { connect, createServer } from 'node:net'
import { createInterface } from 'node:readline'
import { finish, open, record, sleep, test } from './tab.mjs'
import { Raw, profileWith } from './raw.mjs'
const minutes = Number(process.argv[2] ?? 15)
const profile = await profileWith('life', 'draw')
const file = `${profile}/settings.json`; let was = { version: 1, values: {} }; try { was = JSON.parse(readFileSync(file, 'utf8')) } catch {}
writeFileSync(file, JSON.stringify({ ...was, values: { ...was.values, 'performance.memorySaver': true, 'performance.sleepAfter': '15m', 'performance.energySaver': 'battery' } }))

const echo = createServer((s) => { s.setNoDelay(true); s.on('error', () => {}); s.pipe(s) }).listen(27740, '127.0.0.1')
const outside = { life: [], draw: [] }
/** Asks the program's server once a second from outside the browser. */
function asker (name, port) {
  let sent = 0; const s = connect(port, '127.0.0.1'); s.on('error', (e) => { outside[name].push(`error ${e.code}`) }); s.on('close', () => { outside[name].push('closed') })
  createInterface({ input: s }).on('error', () => {}).on('line', () => { outside[name].push(performance.now() - sent) })
  return setInterval(() => { sent = performance.now(); s.write('are you there\n') }, 1000)
}
const taken = (name) => { const all = outside[name].splice(0), ms = all.filter((x) => typeof x === 'number').sort((a, b) => a - b); return { answers: ms.length, p50: Math.round(ms[ms.length >> 1] ?? -1), max: Math.round(ms.at(-1) ?? -1), odd: all.filter((x) => typeof x !== 'number') } }

const b = await Raw.start(profile)
const life = await b.go('https://java-life.orivon.test/'), draw = await b.go('https://java-draw.orivon.test/')
await life.java('it', 'Back', [36000, 15, 27741, 27740]); await life.says('it', 'listening')
await draw.java('it', 'Draw', [36000, 15, 27742, 27740], { windows: true }); await draw.says('it', 'listening')
await sleep(2000); record('both serve', await open(27741) && await open(27742), { life: await life.state('it'), draw: await draw.state('it'), tabs: await b.contents() })
const timers = [asker('life', 27741), asker('draw', 27742)]
const from = {}
async function phase (name, seconds, act) {
  await act?.()
  for (const t of ['life', 'draw']) { taken(t); from[t] = (await { life, draw }[t].state('it')).out.length }
  await sleep(seconds * 1000)
  for (const [t, tab] of Object.entries({ life, draw })) {
    await test(`${name}: ${t}`, async () => {
      const s = await tab.state('it'), lines = s.out.slice(from[t]).split('\n').filter(Boolean), out = taken(t), visible = await tab.run('document.visibilityState')
      const worst = Math.max(0, ...lines.map((line) => Number(/sleep100 \d+x p50 ([\d.]+)/.exec(line)?.[1] ?? 1e9)))
      return { ok: s.ended === undefined && lines.length >= Math.floor(seconds / 15) - 1 && worst < 20 && out.answers >= seconds * 0.9 && out.odd.length === 0, visible, outside: out, worstMedianOfSleep100: worst, lines: lines.length > 6 ? [...lines.slice(0, 2), '...', ...lines.slice(-3)] : lines }
    })
  }
}
await phase('draw in front', 60)
await phase('life in front', 60, async () => { await b.front(life.key) })
await phase('both behind another tab', minutes * 60, async () => { await b.go('about:blank', { ready: false }).catch(async () => { await b.chrome('void document.querySelector("#new-tab").click()') }) })
await test('the browser puts neither to sleep', async () => { const asleep = await b.app.evaluate(async (_electron, ago) => await globalThis.__orivonSweepNow(ago), { [life.key]: 7_200_000, [draw.key]: 7_200_000 }); return { ok: (await life.state('it')).ended === undefined, asleep } })
await phase('minimised', 180, async () => { await b.window('minimize') })
await phase('window hidden', 60, async () => { await b.window('hide') })
await phase('window back, draw in front', 45, async () => { await b.window('show'); await b.window('restore'); await b.front(draw.key) })
const all = () => b.processes().map(({ pid }) => pid)
await test('the computer slept for 90 s', async () => {
  const pids = all(); for (const pid of pids) process.kill(pid, 'SIGSTOP')
  await sleep(90_000); for (const pid of pids.reverse()) process.kill(pid, 'SIGCONT')
  await sleep(1000); return { ok: (await life.state('it')).ended === undefined && (await draw.state('it')).ended === undefined }
})
await phase('after the sleep', 60)
record('memory', true, { life: await life.memory(), draw: await draw.memory() })
for (const t of timers) clearInterval(t)
await test('both end when asked', async () => { await life.life('kill', 'it', 'SIGTERM'); await draw.life('kill', 'it', 'SIGTERM'); const x = await life.ended('it'), y = await draw.ended('it'); return { ok: x.code === 143 && y.code === 143, err: [x.err.slice(-400), y.err.slice(-400)] } })
await b.close(); echo.close(); finish(); process.exit(0)
