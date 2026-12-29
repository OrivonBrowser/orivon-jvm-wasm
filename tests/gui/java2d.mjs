// GUI_JARS=<folder>/j2demo.jar gui.mjs java2d.mjs: Oracle's demo of Java 2D, each of its tabs opened; a picture of each.
import { rpc, sleep, Tab, OUT } from './gui.mjs'
const xs = [176, 262, 330, 402, 472, 532, 592, 642, 689, 743, 817]
const t = await Tab.start('-jar', [], { args: ['j2demo.jar'] })
await sleep(14000)
for (let i = 0; i < xs.length; i++) {
  await rpc(`await c.view.mouse.click(${xs[i]}, 72); return 1`); await sleep(4000)
  await rpc(`await c.view.screenshot({ path: '${OUT}/out/java2d-${i}.png', clip: { x: 0, y: 0, width: 900, height: 620 } }); return 1`)
  await t.pump(); const s = await t.state(); if (s.err.length > 0 || s.closed) { console.log('after tab', i, s.err.slice(0, 2000), s.closed); if (s.closed) break }
}
console.log('err', (await t.errors()).slice(0, 2500)); await t.close()
