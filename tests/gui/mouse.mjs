// gui.mjs mouse.mjs: what Java sees of the mouse: buttons, double clicks, drags, the wheel, keys held, on both sides.
import { Desktop, Tab, rpc, sleep } from './gui.mjs'
const d = await Desktop.start('Keys'), t = await Tab.start('Keys')
await d.line(60); await t.line(120); await sleep(1500)
const cv = `const b = await c.view.locator('.orv-window canvas').first().boundingBox(); const insets = await Promise.resolve(); `
// the panel's origin inside the window: asked of the page as window box + Java's insets (decorations of 4 and 28)
const P = (x, y) => [x + 4, y + 28]
const both = async (label, desk, code) => {
  await d.cmd('clear'); await t.cmd('clear')
  await d.cmd('do ' + desk); await rpc(`const b = await c.view.locator('.orv-window').first().boundingBox(); const m = c.view.mouse; const P = (x, y) => [b.x + x + 4, b.y + y + 28]; ${code}; return 1`); await sleep(500)
  const a = await d.cmd('dump'), c2 = await t.cmd('dump')
  console.log(a === c2 ? `same ${label}` : `DIFF ${label}\n  d ${a.split('|')[1]}\n  t ${c2.split('|')[1]}`)
}
await both('move in', 'M100,100', 'await m.move(...P(100,100))')
for (const [n, b] of [['left', 'left'], ['middle', 'middle'], ['right', 'right']]) { const i = { left: 1, middle: 2, right: 3 }[n]
  await both(n + ' click', `M100,100 B${i} b${i}`, `await m.move(...P(100,100)); await m.down({ button: '${b}' }); await m.up({ button: '${b}' })`) }
await both('double click', 'M100,100 B1 b1 B1 b1', 'await m.move(...P(100,100)); await m.down(); await m.up(); await m.down({clickCount:2}); await m.up({clickCount:2})')
await both('triple click', 'M100,100 B1 b1 B1 b1 B1 b1', 'await m.move(...P(100,100)); for (let k=1;k<=3;k++){ await m.down({clickCount:k}); await m.up({clickCount:k}) }')
await both('drag out of window', 'M100,100 B1 M600,400 b1', 'await m.move(...P(100,100)); await m.down(); await m.move(...P(600,400), {steps:1}); await m.up()')
await both('drag back in', 'M100,100 B3 M350,100 M150,100 b3', 'await m.move(...P(100,100)); await m.down({button:"right"}); await m.move(...P(350,100)); await m.move(...P(150,100)); await m.up({button:"right"})')
await both('leave', 'M100,100 M500,400', 'await m.move(...P(100,100)); await m.move(...P(500,400))')
await both('wheel down', 'M100,100 W1', 'await m.move(...P(100,100)); await m.wheel(0,100)')
await both('wheel up 3', 'M100,100 W-3', 'await m.move(...P(100,100)); for (let k=0;k<3;k++) await m.wheel(0,-100)')
await both('shift wheel', 'M100,100 +16 W1 -16', 'await m.move(...P(100,100)); await c.view.keyboard.down("Shift"); await m.wheel(0,100); await c.view.keyboard.up("Shift")')
await both('horizontal wheel', 'M100,100 +16 W1 -16', 'await m.move(...P(100,100)); await m.wheel(100,0)')
await both('ctrl click', 'M100,100 +17 B1 b1 -17', 'await m.move(...P(100,100)); await c.view.keyboard.down("Control"); await m.down(); await m.up(); await c.view.keyboard.up("Control")')
for (const [label, code] of [['fine wheel 10px x10', 'await m.move(...P(100,100)); for (let k=0;k<10;k++) { await m.wheel(0,10); await new Promise(r=>setTimeout(r,20)) }'],
  ['wheel 3px x5', 'await m.move(...P(100,100)); for (let k=0;k<5;k++) await m.wheel(0,3)'],
  ['back button', `const s = c.state.cdp ??= await c.view.context().newCDPSession(c.view); const [x,y] = P(100,100); for (const [button, bits] of [['back', 8], ['forward', 16]]) { await s.send('Input.dispatchMouseEvent', { type: 'mousePressed', x, y, button, buttons: bits, clickCount: 1 }); await s.send('Input.dispatchMouseEvent', { type: 'mouseReleased', x, y, button, buttons: 0, clickCount: 1 }) }`]]) {
  await t.cmd('clear'); await rpc(`const b = await c.view.locator('.orv-window').first().boundingBox(); const m = c.view.mouse; const P = (x, y) => [b.x + x + 4, b.y + y + 28]; ${code}; return 1`); await sleep(500); console.log('tab only', label, (await t.cmd('dump')).split('|')[1]) }
await d.cmd('clear'); await d.cmd('do M100,100 B4 b4 B5 b5'); console.log('desktop 4/5', (await d.cmd('dump')).split('|')[1])
console.log(await t.errors()); await d.close(); await t.close()
