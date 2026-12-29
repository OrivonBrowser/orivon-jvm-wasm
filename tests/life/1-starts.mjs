// Started again and again: 50 times in one page, one after the other, and 2, 5 and 10 at once; the time of each, and the memory and the threads of the tab.
import { Browser, busy, finish, record, sleep, test } from './tab.mjs'
const b = await Browser.start()
const tab = await b.go(`${await b.install('life')}/`)
const pid = await tab.pid()
const measure = async () => { await tab.main('invalidate').catch(() => {}); await sleep(200); const m = await tab.memory(); return { pss: m.pss, threads: m.threads } }
await test('fifty starts, one after the other', async () => {
  const rows = []
  for (let i = 1; i <= 50; i++) { const s = await tab.whole(`h${i}`, 'Life', ['sum', '5']); if (s.code !== 0) return { ok: false, i, s }; await tab.life('forget', `h${i}`); rows.push({ i, first: s.first, ended: s.ended, ...(await measure()) }); if (i % 5 === 0 || i < 3) record(`start ${i}`, true, rows.at(-1)) }
  await sleep(5000); const later = await measure()
  const mean = (list, key) => Math.round(list.reduce((sum, row) => sum + row[key], 0) / list.length)
  const early = rows.slice(4, 14), late = rows.slice(-10)
  return { ok: mean(late, 'ended') < mean(early, 'ended') * 1.3 && mean(late, 'pss') < mean(early, 'pss') + 60 && later.threads <= rows[4].threads + 2, early: [mean(early, 'ended'), mean(early, 'pss')], late: [mean(late, 'ended'), mean(late, 'pss')], later, first: rows[0] }
})
await test('two starts by code that does not wait, child_process.spawn', async () => {
  await tab.java('a', 'Life', ['hello'], { how: 'spawn' }); await tab.java('b', 'Life', ['exit', '7'], { how: 'spawn' })
  const x = await tab.ended('a'), y = await tab.ended('b'); return { ok: x.out === 'hello\n' && x.code === 0 && y.code === 7, x, y }
})
for (const many of [2, 5, 10]) {
  await test(`${many} at once`, async () => {
    const before = await measure()
    for (let i = 0; i < many; i++) await tab.java(`m${i}`, 'Life', ['second', 'sum', '10'].slice(many === 10 ? 1 : 0))
    await sleep(3000); const during = await measure()
    const ends = []; for (let i = 0; i < many; i++) ends.push(await tab.ended(`m${i}`, 240_000))
    await sleep(2000)
    return { ok: ends.every(({ code, out }) => code === 0 && /sum 41544755660/.test(out)), before, during, after: await measure(), ended: ends.map(({ ended }) => ended), odd: ends.filter(({ code }) => code !== 0).map(({ code, signal, out, err }) => ({ code, signal, out, err: err.slice(0, 500) })) }
  })
}
await test('ten that wait at once, and an eleventh', async () => {
  for (let i = 0; i < 10; i++) { await tab.java(`w${i}`, 'Life', ['echo']) }
  await sleep(6000); const during = await measure()
  const s = await tab.whole('eleventh', 'Life', ['hello'])
  for (let i = 0; i < 10; i++) { await tab.life('write', `w${i}`, `line ${i}\n`); await tab.life('end', `w${i}`) }
  const ends = []; for (let i = 0; i < 10; i++) ends.push(await tab.ended(`w${i}`))
  return { ok: s.out === 'hello\n' && ends.every(({ out, code }, i) => out === `echo line ${i}\nend of input\n` && code === 0), during, after: await measure(), eleventh: s.ended, ends: ends.map(({ out, code }) => [out, code]) }
})
await test('nothing of them is left', async () => { await sleep(1000); return { ok: await busy(pid) < 0.05, names: (await tab.life('names')).filter((name) => name.includes('runs')), ...(await measure()) } })
await b.close(); finish()
