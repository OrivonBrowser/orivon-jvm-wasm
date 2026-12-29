// Not run by itself: the actions of the other scripts (click, key, wheel, drag), done in the tab.
import { rpc, sleep } from './gui.mjs'
const KEYS = { ctrl: 'Control', alt: 'Alt', shift: 'Shift', UP: 'ArrowUp', DOWN: 'ArrowDown', LEFT: 'ArrowLeft', RIGHT: 'ArrowRight', BACK_SPACE: 'Backspace', TAB: 'Tab', ENTER: 'Enter', SPACE: 'Space', HOME: 'Home', END: 'End', ESCAPE: 'Escape' }
const key = (s) => s.split(' ').map((k) => KEYS[k] ?? (k.length === 1 ? k.toLowerCase() : k)).join('+')

export async function tabAct (t, item, spec, target = '-') {
  const i = spec.indexOf(':'), kind = spec.slice(0, i), rest = spec.slice(i + 1)
  if (kind === 's') return sleep(Number(rest))
  if (kind === 't') return rpc(`await c.view.keyboard.type(${JSON.stringify(rest)}, { delay: 20 }); return 1`)
  if (kind === 'k') return rpc(`await c.view.keyboard.press(${JSON.stringify(key(rest))}); return 1`)
  const pts = []
  for (const p of rest.split('>')) { const [a, b] = p.split(','); const at = await t.cmd(`where ${target} ${a},${b}`); pts.push(at.split(' ').slice(1).map(Number)) }
  const title = target === '-' ? item : 'AWT'
  const code = `const box = await c.view.locator('.orv-window', { has: c.view.locator('.orv-name', { hasText: ${JSON.stringify(title)} }) }).first().boundingBox()
    const P = ${JSON.stringify(pts)}.map(([x, y]) => [box.x + x + 0.5, box.y + y + 0.5]); const m = c.view.mouse; const kind = ${JSON.stringify(kind)}
    await m.move(...P[0])
    if (kind === 'c') { await m.down(); await m.up() } else if (kind === 'rc') { await m.down({ button: 'right' }); await m.up({ button: 'right' }) }
    else if (kind === 'dc') { await m.down(); await m.up(); await m.down({ clickCount: 2 }); await m.up({ clickCount: 2 }) }
    else if (kind === 'd') { await m.down(); await m.move(...P[1], { steps: 5 }); await m.up() }
    else if (kind === 'w') { const n = ${Number(rest.split(',')[2] ?? 0)}; for (let k = 0; k < Math.abs(n); k++) { await m.wheel(0, Math.sign(n) * 100); await new Promise((r) => setTimeout(r, 30)) } }
    return 1`
  await rpc(code)
  await sleep(400)
}

