// AWT's widgets: the frame of Gallery.awtFrame, each used on both sides, states compared, both screens kept.
import { Desktop, Tab, rpc, sleep, OUT, display } from './gui.mjs'
import { execFileSync } from 'node:child_process'
import { tabAct } from './act.mjs'
const d = await Desktop.start('Gallery'), t = await Tab.start('Gallery')
await d.line(120); await t.line(120)
await d.cmd('awt'); await t.cmd('awt'); await sleep(1500)
const shots = async (n) => {
  execFileSync('import', ['-display', (await display()).name, '-window', 'root', '-crop', '520x445+0+0', `${OUT}/out/awt-${n}.d.png`])
  await rpc(`await c.view.screenshot({ path: '${OUT}/out/awt-${n}.t.png', clip: { x: 0, y: 0, width: 540, height: 480 } }); return 1`)
}
await shots('start')
const steps = [
  ['Button', 'c:.5,.5'], ['Checkbox', 'c:.1,.5'], ['r2', 'c:.2,.5'], ['Choice', 'c:.5,.5'], ['Choice', 'c:.5,2.1'], ['Choice', 'k:DOWN'],
  ['List', 'c:.3,.1'], ['List', 'c:.3,.3'], ['List', 'dc:.3,.5'], ['List', 'w:.5,.5,3'], ['TextField', 'c:.5,.5'], ['TextField', 'k:END'], ['TextField', 't: typed'], ['TextField', 'k:ENTER'],
  ['TextArea', 'c:.2,.1'], ['TextArea', 'k:HOME'], ['TextArea', 't:ab'], ['TextArea', 'k:ENTER'], ['Scrollbar', 'c:.97,.5'], ['Scrollbar', 'c:.8,.5'], ['Scrollbar', 'd:.3,.5>.6,.5'],
  ['ScrollPane', 'w:.5,.5,2'], ['Canvas', 'c:.25,.5'], ['Canvas', 'rc:.75,.5'], ['PopupMenu', 'rc:.3,.5'], ['PopupMenu', 'k:DOWN'], ['PopupMenu', 'k:ENTER'],
  ['Label', 'k:ctrl I'], ['Label', 'c:.5,.5'], ['Panel', 'k:TAB'], ['Panel', 'k:TAB']
]
let n = 0
for (const [name, act] of steps) {
  n++
  await d.cmd(`act ${name} ${act}`)
  await tabAct(t, 'AWT', act, name)
  const a = await d.cmd('state awt'), b = await t.cmd('state awt')
  console.log(a === b ? `same ${n} ${name} ${act}` : `DIFF ${n} ${name} ${act}\n  desktop: ${a}\n  tab:     ${b}`)
  if (['4', '25'].includes(String(n))) await shots(n)
}
await shots('end')
console.log('desktop', (await d.errors()).slice(-600)); console.log('tab', (await t.errors()).slice(-1500))
await d.close(); await t.close()
