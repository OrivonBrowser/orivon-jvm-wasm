// The limits of the engine, of the host and of the site, one program of Limits.java each, in a tab loaded anew: what desktop Java prints too (but for lines that begin with "~"),
// how long it took, the tab's largest memory, and that the page starts another Java afterwards.
import { Browser, busy, finish, sleep, test } from './tab.mjs'
import { desktop } from './desktop.mjs'
const b = await Browser.start()
const origin = await b.install('life')
const tab = await b.go(`${origin}/`)
const plain = (text) => text.split('\n').filter((line) => !line.startsWith('~')).join('\n')
const asides = (text) => text.split('\n').filter((line) => line.startsWith('~')).map((line) => line.slice(1))

/** `wanted`: what desktop prints under the same options, or a pattern where desktop has another limit. */
async function limit (name, args, { vm = [], ms = 600_000, wanted, desk = args, main = 'Limits' } = {}) {
  await test(name, async () => {
    const want = wanted ?? plain((await desktop(main, desk, { ms, vm: vm.filter((one) => !/Wasm|Metaspace/.test(one)) })).out)
    await tab.reload()
    let peak = 0, threads = 0, done = false
    await tab.java('it', main, args, { vm })
    const watch = (async () => { while (!done) { const m = await tab.memory().catch(() => undefined); peak = Math.max(peak, m?.pss ?? 0); threads = Math.max(threads, m?.threads ?? 0); await sleep(1500) } })()
    let s, dead
    try { s = await tab.ended('it', ms) } catch (error) { dead = String(error.message) } finally { done = true; await watch }
    if (dead !== undefined) { await tab.main('loadURL', `${origin}/`).catch(() => {}); await tab.ready(); return { ok: false, dead, peak, threads } }
    if (s.ended === undefined) await tab.life('kill', 'it', 'SIGKILL')
    const again = await tab.whole('again', 'Life', ['hello'], {}, 30_000), got = plain(s.out)
    return { ok: s.ended !== undefined && (wanted === undefined ? got === want && s.code === 0 : want.test(got) && (s.code === 0 || want.test(s.err))) && again.out === 'hello\n', took: s.ended, peak, threads, code: s.code, signal: s.signal, got: got.slice(-600), ...(got === want ? {} : { want: String(want).slice(-600) }), asides: asides(s.out).slice(-16), err: s.err.slice(0, 900), error: s.error, again: again.out || again }
  })
}
await limit('10,000 compiled methods', ['methods', 10_000, 50, 250])
await limit('60,000 compiled methods, more than the table has places', ['methods', 60_000, 50, 250], { ms: 900_000 })
await limit('a compile storm of eight threads', ['storm', 8, 2000])
await limit('a method of nearly 64 KB', ['bigmethod', 6800])
await limit('512 threads and one more', ['threads', 600], { wanted: /round 0 over, sum 83089511320\n[^]*round 1 over, sum 83089511320\n/ })
await limit('5 threads started and ended 1,000 times', ['churn', 5000])
await limit('200 threads that all take 1,000 compiled methods', ['threadmethods', 200, 1000], { wanted: /started 200, done 200, wrong 0/ })
await limit('200 threads that all take 5,000 compiled methods', ['threadmethods', 200, 5000], { wanted: /started 200, done 200, wrong 0/, ms: 1_200_000 })
await limit('2,000 class loaders made and dropped', ['loaders', 2000, 5])
await limit('OutOfMemoryError caught 100 times, -Xmx64m', ['heap', 100], { vm: ['-Xmx64m'] })
await limit('OutOfMemoryError caught 8 times, -Xmx512m', ['heap', 8])
for (const size of ['64m', '256m', '1g', '1500m', '2g', '2500m', '3g', '3500m', '4g']) await limit(`-Xmx${size}`, ['max'], { vm: [`-Xmx${size}`], wanted: /max \d+|heap|memory/i })
await limit('direct buffers to the end, three times', ['direct', 3], { wanted: /caught 3/ })
await limit('classes until the metaspace is full', ['meta', 20_000], { vm: ['-XX:MaxMetaspaceSize=64m'], wanted: /Metaspace\nsum 12463426698/ })
await limit('100,000 small files', ['many', '/many', 100_000], { desk: ['many', '/tmp/life-many', 100_000], ms: 1_800_000 })
await limit('a file of 5 GB', ['large', '/large', 5000], { desk: ['large', '/tmp/life-large', 5000], ms: 900_000 })

await test('DevTools open while it runs', async () => {
  await tab.reload(); const alone = await tab.whole('alone', 'Life', ['sum', '100'])
  await tab.main('openDevTools', { mode: 'detach' }); await sleep(4000)
  const beside = await tab.whole('beside', 'Life', ['sum', '100']), many = await tab.whole('many', 'Limits', ['threads', 100]), storm = await tab.whole('storm', 'Limits', ['storm', 4, 500])
  await tab.java('hung', 'Life', ['hung', 'loop']); await tab.says('hung', 'hanging'); await tab.life('kill', 'hung', 'SIGKILL'); const hung = await tab.ended('hung', 10_000)
  const peak = b.processes().map(({ type, pss }) => `${type} ${pss}`)
  await tab.main('closeDevTools'); await sleep(1000); const after = await tab.whole('after', 'Life', ['sum', '100'])
  return { ok: [alone, beside, many, storm, after].every(({ code }) => code === 0) && hung.signal === 'SIGKILL', times: [alone, beside, after].map(({ ended }) => ended), many: many.out, storm: storm.out, hung: [hung.code, hung.signal], peak }
})
await test('nothing of them runs on', async () => ({ ok: await busy(await tab.pid()) < 0.1 }))
await b.close(); finish()
