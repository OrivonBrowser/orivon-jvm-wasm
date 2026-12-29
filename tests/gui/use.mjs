// GUI_JARS=<jar>,... gui.mjs use.mjs <name> <seconds> <jar> [args...] -- <step>...: a real program opened in the tab and used by hand; a picture where a step says so, and
// what it wrote on standard error at the end. <jar> is run by `-jar`; `-cp` in its place takes a class and its arguments. Places are those of Java's screen.
//   c:x,y  rc:x,y  dc:x,y  a click, by the right button, twice     d:x,y>x,y  a drag     w:x,y,n  the wheel     m:x,y  only there
//   k:Control+o  a key     t:text  typed     s:ms  waits     p:name  $GUI_OUT/out/<program>-<name>.png     q  how many windows, and their titles
import { Tab, OUT, rpc, sleep } from './gui.mjs'
const words = process.argv.slice(2), at = words.indexOf('--'), [name, seconds, first, ...args] = words.slice(0, at), steps = words.slice(at + 1)
const t = first === '-cp' ? await Tab.start(args[0], [], { args: args.slice(1) }) : await Tab.start('-jar', [], { args: [first, ...args] })
const titles = () => rpc('return await c.view.evaluate(() => [...document.querySelectorAll(".orv-window:not([hidden])")].filter((w) => w.offsetWidth).map((w) => `${w.querySelector(".orv-name")?.textContent ?? "-"} ${w.offsetLeft},${w.offsetTop} ${w.offsetWidth}x${w.offsetHeight}`))')
const began = Date.now()
while (!t.dead && Date.now() - began < Number(seconds) * 1000 && !await rpc('return await c.view.evaluate(() => document.querySelectorAll(".orv-window:not(.orv-blank):not([hidden])").length)')) await sleep(300)
console.log(`${name}: a window after ${Date.now() - began} ms`)
await sleep(4000)
for (const step of steps) {
  if (t.dead) { console.log(`ended with ${t.code} before ${step}`); break }
  const i = step.indexOf(':'), kind = i < 0 ? step : step.slice(0, i), rest = step.slice(i + 1), places = kind === 'd' ? rest.split('>').map((p) => p.split(',').map(Number)) : [rest.split(',').map(Number)]
  if (kind === 's') await sleep(Number(rest))
  else if (kind === 'q') console.log('windows:', (await titles()).join(' | '))
  else if (kind === 'p') await rpc(`await c.view.screenshot({ path: '${OUT}/out/${name}-${rest}.png', clip: { x: 0, y: 0, width: 1000, height: 700 } })`)
  else if (kind === 'k') await rpc(`await c.view.keyboard.press(${JSON.stringify(rest)})`)
  else if (kind === 't') await rpc(`await c.view.keyboard.type(${JSON.stringify(rest)}, { delay: 15 })`)
  else await rpc(`const m = c.view.mouse, P = ${JSON.stringify(places)}, kind = ${JSON.stringify(kind)}; await m.move(P[0][0], P[0][1])
    if (kind === 'c') { await m.down(); await m.up() } else if (kind === 'rc') { await m.down({ button: 'right' }); await m.up({ button: 'right' }) }
    else if (kind === 'dc') for (const clickCount of [1, 2]) { await m.down({ clickCount }); await m.up({ clickCount }) }
    else if (kind === 'd') { await m.down(); await m.move(P[1][0], P[1][1], { steps: 8 }); await m.up() }
    else if (kind === 'w') for (let k = 0; k < Math.abs(P[0][2]); k++) await m.wheel(0, Math.sign(P[0][2]) * 100)`)
  if (kind !== 's' && kind !== 'q') await sleep(700)
}
console.log('windows at the end:', (await titles()).join(' | ')); console.log('standard error:', t.err.slice(0, 2500) || 'nothing'); if (t.dead) console.log('ended', t.code, t.error ?? '')
await t.close()
