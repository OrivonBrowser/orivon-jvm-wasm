// gui.mjs awt2.mjs: List, ScrollPane and Choice of AWT, used step by step on both sides.
import { Desktop, Tab, rpc, sleep } from './gui.mjs'
import { tabAct } from './act.mjs'
const sets = { list: [['List', 'c:.3,.1'], ['List', 'c:.3,.3'], ['List', 'c:.3,.3']], wheel: [['ScrollPane', 'w:.5,.5,2'], ['ScrollPane', 'w:.5,.5,2']], choice: [['Choice', 'c:.5,.5'], ['Choice', 'k:ESCAPE'], ['Choice', 'k:DOWN'], ['Choice', 'k:DOWN']] }
const d = await Desktop.start('Gallery'), t = await Tab.start('Gallery')
await d.line(120); await t.line(120); await d.cmd('awt'); await t.cmd('awt'); await sleep(1500)
for (const [name, steps] of Object.entries(sets)) {
  for (const [n, act] of steps) { await d.cmd(`act ${n} ${act}`); await tabAct(t, 'AWT', act, n)
    const pick = (s) => s.replace(/.*? (Choice=\S+) (List=\[[^\]]*\]).*(ScrollPane=\S+)\s+LOG (.*)/, '$1 $2 $3 LOG $4')
    console.log(name, act, '| desktop', pick(await d.cmd('state awt')), '| tab', pick(await t.cmd('state awt'))) }
}
await d.close(); await t.close()
