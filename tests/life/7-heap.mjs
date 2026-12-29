// 7-heap.mjs: what the page's own thread keeps, after forced collections, while a program writes, reads and deletes 20 files a second. Red while it grows by more than
// 3 MB between the first minute and the fourth (notes/host-faults/closed-files-kept.c).
import { Browser, finish, sleep, test } from './tab.mjs'
const b = await Browser.start()
const origin = await b.install('life')
const heap = async (tab) => await b.app.evaluate(async ({ webContents }, id) => {
  const d = webContents.fromId(id).debugger; if (!d.isAttached()) d.attach('1.3')
  for (let i = 0; i < 4; i++) { await d.sendCommand('HeapProfiler.collectGarbage'); await new Promise((resolve) => setTimeout(resolve, 700)) }
  return Math.round((await d.sendCommand('Runtime.getHeapUsage')).usedSize / 1024)
}, tab.id)
await test('files opened and closed by a program that runs on: the page keeps nothing of them', async () => {
  const tab = await b.go(`${origin}/`, { beside: true })
  await tab.java('it', 'Soak', [5, 27752, 0, 0, 0]); await sleep(60_000); const first = await heap(tab)
  await sleep(180_000); const last = await heap(tab), state = await tab.state('it')
  return { ok: last - first < 3000, kb: [first, last], pss: (await tab.memory()).pss, said: state.out.split('\n').filter((line) => line.startsWith('minute')).at(-1) }
})
await b.close(); finish()
