// 5-hours.mjs soak|churn|bench <minutes>: a program for hours in one tab (churn: Soak without clients, 30 class loaders and 40 threads a second). Each minute a line: the memory of the tab's process (PSS, MB), of the whole browser, and what the program says.
import { Browser, finish, record, sleep } from './tab.mjs'
const [what = 'soak', minutes = '180'] = process.argv.slice(2)
const b = await Browser.start()
const site = what === 'bench' ? 'bench' : 'life'
const tab = await b.go(`${await b.install(site)}/`)
if (what === 'bench') await tab.java('it', 'BenchLoop', [minutes]); else await tab.java('it', 'Soak', what === 'churn' ? [minutes, 27751, 30, 40, 0] : [minutes, 27750, 1, 2, 2])
let lines = 0, state, dead
for (let minute = 1; minute <= Number(minutes) + 10; minute++) {
  await sleep(60_000)
  try {
    state = await tab.state('it')
    const all = state.out.split('\n').slice(0, -1), pid = await tab.pid(), list = b.processes(), mine = list.find((one) => one.pid === pid)
    const usage = await tab.run('({ page: performance.memory?.usedJSHeapSize >> 20 })')
    record(`minute ${minute}`, true, { tab: mine.pss, threads: mine.threads, browser: list.reduce((sum, { pss }) => sum + pss, 0), page: usage.page, said: all.slice(lines).join(' // '), err: state.err.slice(-300) })
    lines = all.length
    if (state.ended !== undefined) break
  } catch (error) { dead = String(error.message); record(`minute ${minute}`, false, { threw: dead }); break }
}
record(`${what} for ${minutes} minutes`, dead === undefined && state.code === 0 && state.out.includes('over, wrong 0'), { code: state?.code, signal: state?.signal, last: state?.out.slice(-900), err: state?.err.slice(-2000), dead })
await b.close(); finish()
