// 6-code.mjs [loaders]: compiled code in one tab. Class loaders made and dropped, held to what leak.sh holds (150 MB of growth from a third of the run to its end); then an
// engine without memory for every 5th and every 2nd module Java makes (tests/jit/no-room.cjs, put into the page's Workers): the answers have to be the same.
import { readFileSync } from 'node:fs'
import { Browser, finish, sleep, test, until } from './tab.mjs'
const [count = '15000'] = process.argv.slice(2)
const b = await Browser.start()
const origin = await b.install('life')
await test(`${count} loaders: memory`, async () => {
  const tab = await b.go(`${origin}/`, { beside: true }), began = Date.now()
  await tab.java('it', 'Limits', ['loaders', count, 5])
  let third, last = 0, state; const seen = []
  for (let n = 0; ; n++) {
    await sleep(1000); state = await tab.state('it')
    if (state.ended !== undefined || Date.now() - began > 3_600_000) break
    last = (await tab.memory()).pss; if (n % 10 === 0) seen.push(last)
    if (third === undefined && state.out.includes(`~${Number(count) / 10 * 3} loaders`)) third = last
  }
  const threads = (await tab.memory()).threads
  return { ok: state.code === 0 && third !== undefined && last - third < 150, third, last, threads, seen, seconds: Math.round((Date.now() - began) / 1000), out: state.out.slice(-900), err: state.err.slice(-300) }
})
const file = readFileSync(new URL('../jit/no-room.cjs', import.meta.url), 'utf8')
for (const every of [undefined, 5, 2]) {
  await test(every === undefined ? 'every module has room' : `no room for every module of ${every}`, async () => {
    const tab = await b.go(`${origin}/`, { beside: true })
    if (every !== undefined) await tab.inWorkers(`{ const process = { env: { NO_ROOM: '${every}' }, stderr: { write: (text) => { console.log(text.trim()) } } };\n${file}\n}`, 'no room')
    const s = await tab.whole('it', 'Limits', ['methods', 10_000, 100, 300], {}, 900_000), refused = every === undefined ? 0 : await tab.counted()
    const s2 = await tab.whole('two', 'Limits', ['storm', 8, 2000], {}, 900_000), more = every === undefined ? 0 : await tab.counted()
    await tab.close()
    const answers = (text) => text.split('\n').filter((line) => line !== '' && !line.startsWith('~')).join('\n')
    return { ok: s.code === 0 && s2.code === 0 && answers(s.out).includes('first round wrong 0\nwrong 0') && answers(s2.out) === 'wrong 0' && (every === undefined || more > 0), refused, more, ended: [s.ended, s2.ended], out: s.out + s2.out, err: (s.err + s2.err).slice(-400) }
  })
}
await b.close(); finish()
