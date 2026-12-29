import { Browser, finish, record, sleep } from './tab.mjs'
const [count = '15', dir] = process.argv.slice(2)
const b = await Browser.start()
const tab = await b.go(`${await b.install('life', undefined, dir)}/`)
const n = async () => { const m = await tab.memory(); return [m.threads, m.pss] }
const all = []
for (let i = 0; i < Number(count); i++) { const s = await tab.whole(`h${i}`, 'Life', ['hello']); await tab.life('forget', `h${i}`); all.push(s.ended); if (i % 5 === 4) record(`start ${i + 1}`, true, { ended: s.ended, n: await n() }) }
await sleep(25000); record('after 25 s', true, { n: await n(), all })
if (process.argv[4] !== undefined) { console.log('## holds', await tab.pid()); await sleep(Number(process.argv[4]) * 1000) }
await b.close(); finish()
