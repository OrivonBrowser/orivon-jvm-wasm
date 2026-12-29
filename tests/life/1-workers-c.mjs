import { createHash } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { Browser, finish, record, sleep } from './tab.mjs'
const [count, dir] = process.argv.slice(2)
const sha256 = createHash('sha256').update(readFileSync(`${dir}/ended.wasm`)).digest('hex')
const b = await Browser.start(), tab = await b.go(`${await b.install('life', undefined, dir)}/`)
const n = async () => { const m = await tab.memory(); return [m.threads, m.pss] }
for (const how of ['sleep', 'wait', 'compute']) {
  for (let i = 1; i <= Number(count); i++) { await tab.java(`e${how}${i}`, '/ended.wasm', [how], { how: { sha256 } }); const s = await tab.ended(`e${how}${i}`); if (i % 5 === 0 || i === 1) record(`${how} ${i}`, s.code === 0, { n: await n(), ended: s.ended, err: s.err }) }
  await sleep(8000); record(`${how} after 8 s`, true, { n: await n() })
}
await b.close(); finish()
