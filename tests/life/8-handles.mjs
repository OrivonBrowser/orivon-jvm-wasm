// 8-handles.mjs [opens]: the page's own heap, after a forced collection, after many files of orivon.fs were opened and closed by the page itself. No Java.
import { Browser, finish, record } from './tab.mjs'
const [count = '3000'] = process.argv.slice(2)
const b = await Browser.start()
const origin = await b.install('life')
const tab = await b.go(`${origin}/`)
await b.app.evaluate(({ webContents }, id) => { webContents.fromId(id).debugger.attach('1.3') }, tab.id)
const heap = async () => await b.app.evaluate(async ({ webContents }, id) => {
  const d = webContents.fromId(id).debugger
  await d.sendCommand('HeapProfiler.collectGarbage'); await d.sendCommand('HeapProfiler.collectGarbage')
  return Math.round((await d.sendCommand('Runtime.getHeapUsage')).usedSize / 1024)
}, tab.id)
for (const what of ['fs.stat (no handle)', 'fs.open and close']) {
  const run = async () => await tab.life('handles', what, Number(count))
  try {
    await run(); const first = await heap(); await run(); const second = await heap(); await run(); const third = await heap()
    const each = Math.round((third - first) * 1024 / (2 * Number(count)))
    record(what, each < 200, { kb: [first, second, third], bytesEach: each, count: Number(count) })
  } catch (error) { record(what, false, { threw: String(error.message).slice(0, 300) }) }
}
await b.close(); finish(); process.exit(0)
