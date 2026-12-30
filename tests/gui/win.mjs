// gui.mjs win.mjs <step>,<step>...: a window moved, resized, hidden and shown by the program, on both sides; `p:` before a step does it in the page.
import { Desktop, Tab, rpc, sleep, OUT } from './gui.mjs'
const steps = process.argv[2].split(',')
const d = await Desktop.start('Win'), t = await Tab.start('Win')
await d.line(60); await t.line(120); await sleep(1500)
const page = async () => rpc(`return await c.view.evaluate(() => [...document.querySelectorAll('.orv-window')].map((w) => ({ t: w.querySelector('.orv-name')?.textContent, cls: w.className.replace('orv-window ', ''), z: getComputedStyle(w).zIndex, box: [w.offsetLeft, w.offsetTop, w.offsetWidth, w.offsetHeight].join(), hid: w.hidden, cur: w.querySelector('canvas')?.style.cursor || w.style.cursor, op: w.style.opacity })))`)
await d.cmd('state'); await t.cmd('state')
for (const s of steps) {
  if (s.startsWith('p:')) { // page-only action
    await rpc(`const w = c.view.locator('.orv-window'); ${s.slice(2)}; return 1`); await sleep(500)
    console.log('PAGE', s.slice(2)); } else { await d.cmd(s); await t.cmd(s); console.log('==', s) }
  console.log('  d', (await d.cmd('state')).slice(6)); console.log('  t', (await t.cmd('state')).slice(6))
  if (process.env.PAGE) console.log('  pg', JSON.stringify(await page()))
  if (t.dead) { console.log('tab ended', t.code); break }
}
await rpc(`await c.view.screenshot({ path: '${OUT}/out/win.png', clip: {x:0,y:0,width:900,height:620} }); return 1`)
console.log(await t.errors()); await d.close(); await t.close()
