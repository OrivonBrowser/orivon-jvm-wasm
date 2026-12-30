// GUI_JARS=<jar> gui.mjs real.mjs <name> <jar> <main|-jar> [seconds] [args...]: a program opened in the tab; its screen kept.
import { Tab, rpc, sleep, OUT } from './gui.mjs'
const [name, jar, main, secs = '25', ...rest] = process.argv.slice(2)
const t = await Tab.start(main === '-jar' ? '-jar' : main, [], { args: main === '-jar' ? [jar, ...rest] : rest })
const began = Date.now(); let first
while (Date.now() - began < Number(secs) * 1000 && !t.dead) { await sleep(1000); if (!first && await rpc('return await c.view.evaluate(() => [...document.querySelectorAll(".orv-window:not(.orv-blank)")].length)')) first = Date.now() - began }
console.log(name, 'first window', first, 'ms; dead', t.dead ?? false, t.code ?? '')
console.log(JSON.stringify(await rpc(`await c.view.screenshot({ path: '${OUT}/out/real-${name}.png', clip: {x:0,y:0,width:900,height:620} }); return await c.view.evaluate(() => [...document.querySelectorAll('.orv-window')].map((w) => [w.querySelector('.orv-name')?.textContent, w.offsetWidth, w.offsetHeight, w.hidden]))`)))
await t.pump(); console.log('OUT', t.buffer.slice(0, 600)); console.log('ERR', (await t.errors()).slice(0, 1800))
if (!process.env.KEEP) await t.close()
