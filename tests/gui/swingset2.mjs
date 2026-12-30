// GUI_JARS=<folder>/swingset2.jar gui.mjs swingset2.mjs: Oracle's demo of Swing, each of its tabs opened; a picture of each.
import { rpc, sleep, Tab, OUT } from './gui.mjs'
const xs = [125, 165, 205, 245, 285, 325, 365, 405, 445, 485, 525, 565, 605, 645, 685, 725]
const t = await Tab.start('-jar', [], { args: ['swingset2.jar'] })
await sleep(15000)
for (let i = 8; i < xs.length; i++) {
  await rpc(`await c.view.mouse.click(${xs[i]}, 70); return 1`); await sleep(2500)
  await rpc(`await c.view.keyboard.press('Escape'); return 1`); await sleep(500)
  await rpc(`await c.view.screenshot({ path: '${OUT}/out/swingset2-${i}.png', clip: { x: 0, y: 0, width: 900, height: 620 } }); return 1`)
  await t.pump()
  const s = await t.state(); if (s.err.length > 0 || s.closed) { console.log('after tab', i, s.err.slice(0, 1500), s.closed); break }
  console.log('tab', i, 'ok')
}
console.log('err', (await t.errors()).slice(0, 1500))
await t.close()
