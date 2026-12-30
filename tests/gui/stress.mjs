// gui.mjs stress.mjs [args...]: windows opened, drawn and closed as fast as they go, for faults that need haste.
import { Tab, rpc, sleep } from './gui.mjs'
const args = process.argv.slice(2)
const t = await Tab.start('Stress', args[0] === 'big' ? ['-Xmx512m'] : [], { args })
const rss = async () => rpc(`return await c.app.evaluate(({ app, webContents }) => { const pid = webContents.getAllWebContents().find((w) => w.getURL().startsWith('${await rpc('return c.url')}'))?.getOSProcessId(); return Math.round((app.getAppMetrics().find((m) => m.pid === pid)?.memory.workingSetSize ?? 0) / 1024) })`)
let seen = 0
while (!t.dead) { await sleep(2000); await t.pump(); const all = t.buffer + (t.other ?? ''); if (all.length > seen) { for (const l of all.slice(seen).split('\n')) if (l) console.log(l, 'tabMB', await rss()); seen = all.length } }
console.log('ended', t.code, (await t.errors()).slice(0, 800))
