// The browser's own process, or all of its processes, standing still while programs write files, talk to a server and compute: what a computer that sleeps, or one that is
// very busy, does to them. On Linux a program waits for as long as it takes and is told of no error.
import { connect, createServer } from 'node:net'
import { finish, sleep, test } from './tab.mjs'
import { Raw, profileWith } from './raw.mjs'
const echo = createServer((s) => { s.setNoDelay(true); s.on('error', () => {}); s.pipe(s) }).listen(27781, '127.0.0.1')
const b = await Raw.start(await profileWith('life'))
const tab = await b.go('https://java-life.orivon.test/')
const stand = async (pids, seconds) => { for (const pid of pids) process.kill(pid, 'SIGSTOP'); await sleep(seconds * 1000); for (const pid of [...pids].reverse()) process.kill(pid, 'SIGCONT') }
let n = 0
for (const [what, seconds] of [['the browser process', 10], ['the browser process', 25], ['the browser process', 25], ['everything', 25], ['everything', 100]]) {
  await test(`${what} stands still for ${seconds} s (${++n})`, async () => {
    const f = `f${n}`, p = `p${n}`, port = 27782 + n
    await tab.java(f, 'Life', ['files', seconds + 25]); await tab.java(p, 'Back', [seconds + 40, 10, port, 27781]); await tab.says(f, 'going'); await tab.says(p, 'listening')
    let heard = 0; const client = connect(port, '127.0.0.1'); client.on('error', () => { heard = NaN }); client.on('data', (d) => { heard += String(d).split('\n').length - 1 }); const timer = setInterval(() => { client.write('x\n') }, 500)
    await sleep(3000)
    await stand(what === 'everything' ? b.processes().map(({ pid }) => pid) : [b.pid], seconds)
    await sleep(6000); heard = 0; await sleep(5000); const now = heard
    const files = await tab.ended(f, 90_000), pings = await tab.ended(p, 90_000); clearInterval(timer); client.destroy()
    return { ok: files.code === 0 && files.out.includes('errors 0\n') && now > 5 && /ping \d+x/.test(pings.out.split('\n').at(-2)), files: files.out.slice(0, 900), heardAfterwards: now, told: pings.out.split('\n').filter((l) => !l.includes(' | ')), pings: pings.out.split('\n').slice(-3).map((l) => l.replace(/sleep100.*(ping[^|]*).*wall/, '$1| wall')), err: files.err + pings.err }
  })
}
await test('a new Java afterwards', async () => ({ ok: (await tab.whole('h', 'Life', ['hello'])).code === 0 }))
await b.close(); echo.close(); finish(); process.exit(0)
