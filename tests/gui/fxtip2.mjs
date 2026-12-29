// gui.mjs fxtip2.mjs: a tooltip of JavaFX while the mouse moves on, on both sides.
import { Desktop, Tab, rpc, sleep, FX } from './gui.mjs'
const d = await Desktop.start('Fx', FX); await d.line(120)
const t = await Tab.start('Fx'); await t.line(120)
for (let run = 0; run < 3; run++) {
  await d.cmd('open Tooltip'); await t.cmd('open Tooltip'); await sleep(1200)
  await d.cmd('act - m:.1,.15'); await rpc(`await c.view.mouse.move(28, 49); return 1`); await sleep(900)
  const a = [await d.cmd('state')], b = [await t.cmd('state')]
  await d.cmd('act - m:.11,.16'); await rpc(`await c.view.mouse.move(30, 50); return 1`); await sleep(900)
  a.push(await d.cmd('state')); b.push(await t.cmd('state'))
  console.log('desktop', a.join(' / '), '| tab', b.join(' / '))
}
await d.close(); await t.close()
