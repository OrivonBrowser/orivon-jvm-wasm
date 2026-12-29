// The least there is: a start, its answer, its end, and the memory of the tab.
import { Browser, finish, test } from './tab.mjs'
const b = await Browser.start()
const origin = await b.install('life')
const tab = await b.go(`${origin}/`)
await test('hello', async () => { const s = await tab.whole('h', 'Life', ['hello']); return { ok: s.out === 'hello\n' && s.code === 0, s, memory: await tab.memory() } })
await test('sum', async () => { const s = await tab.whole('s', 'Life', ['sum', '20']); return { ok: s.code === 0, s } })
await b.close()
finish()
