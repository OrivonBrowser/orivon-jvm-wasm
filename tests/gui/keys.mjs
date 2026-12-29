// keys.mjs: the same key and mouse actions on both sides; what Java saw, side by side.
import { Desktop, Tab, rpc, sleep } from './gui.mjs'
const VK = { a: 65, A: 65, Shift: 16, Control: 17, Alt: 18, Meta: 157 }
// [label, page code (keyboard.press combo) , desktop VK codes pressed in order]
const K = []
const add = (label, combo, ...vks) => K.push([label, combo, vks])
add('a', 'a', 65); add('Shift+a', 'Shift+A', 16, 65); add('1', '1', 49); add('Shift+1', 'Shift+!', 16, 49); add('space', 'Space', 32)
for (let i = 1; i <= 12; i++) add(`F${i}`, `F${i}`, 111 + i)
for (const [n, c, v] of [['up', 'ArrowUp', 38], ['down', 'ArrowDown', 40], ['left', 'ArrowLeft', 37], ['right', 'ArrowRight', 39], ['home', 'Home', 36], ['end', 'End', 35], ['pageup', 'PageUp', 33], ['pagedown', 'PageDown', 34], ['insert', 'Insert', 155], ['delete', 'Delete', 127], ['backspace', 'Backspace', 8], ['enter', 'Enter', 10], ['escape', 'Escape', 27], ['tab', 'Tab', 9], ['capslock', 'CapsLock', 20], ['pause', 'Pause', 19], ['scrolllock', 'ScrollLock', 145], ['contextmenu', 'ContextMenu', 525]]) add(n, c, v)
for (const [n, c, v] of [['comma', ',', 44], ['period', '.', 46], ['slash', '/', 47], ['semicolon', ';', 59], ['equals', '=', 61], ['minus', '-', 45], ['open', '[', 91], ['close', ']', 93], ['backslash', '\\', 92], ['quote', "'", 222], ['backquote', '`', 192]]) add(n, c, v)
for (const [n, c, v] of [['ctrl+a', 'Control+a', 65], ['ctrl+c', 'Control+c', 67], ['ctrl+v', 'Control+v', 86], ['ctrl+x', 'Control+x', 88], ['ctrl+z', 'Control+z', 90], ['ctrl+s', 'Control+s', 83], ['ctrl+w', 'Control+w', 87], ['ctrl+t', 'Control+t', 84], ['ctrl+n', 'Control+n', 78], ['ctrl+f', 'Control+f', 70], ['ctrl+p', 'Control+p', 80], ['ctrl+r', 'Control+r', 82], ['ctrl+l', 'Control+l', 76], ['ctrl+tab', 'Control+Tab', 9], ['ctrl+1', 'Control+1', 49], ['ctrl+plus', 'Control+=', 61]]) add(n, c, 17, v)
for (const [n, c, v] of [['alt+f', 'Alt+f', 70], ['alt+left', 'Alt+ArrowLeft', 37], ['alt+f4', 'Alt+F4', 115], ['alt+d', 'Alt+d', 68]]) add(n, c, 18, v)
add('shift+tab', 'Shift+Tab', 16, 9); add('ctrl+shift+a', 'Control+Shift+A', 17, 16, 65); add('meta+a', 'Meta+a', 524, 65); add('shift', 'Shift', 16); add('control', 'Control', 17); add('alt', 'Alt', 18)
for (let i = 0; i <= 9; i += 3) add(`numpad${i}`, `Numpad${i}`, 96 + i)
add('numpadadd', 'NumpadAdd', 107); add('numpaddecimal', 'NumpadDecimal', 110); add('numpadenter', 'NumpadEnter', 10)

const d = await Desktop.start('Keys'), t = await Tab.start('Keys')
await d.line(60); await t.line(120); await sleep(1500)
const only = process.argv[2]
for (const [label, combo, vks] of K) {
  if (only && !label.startsWith(only)) continue
  await d.cmd('clear'); await t.cmd('clear')
  await d.cmd(`do ${vks.map((v) => `+${v}`).join(' ')} ${[...vks].reverse().map((v) => `-${v}`).join(' ')}`)
  await rpc(`await c.view.keyboard.press(${JSON.stringify(combo)}); return 1`); await sleep(200)
  const a = await d.cmd('dump'), b = await t.cmd('dump')
  // A key that locks is let go again, or all after it is typed in capitals.
  if (/lock$/.test(label)) { await d.cmd(`do +${vks[0]} -${vks[0]}`); await rpc(`await c.view.keyboard.press(${JSON.stringify(combo)}); return 1`) }
  console.log(a === b ? `same ${label}` : `DIFF ${label}\n  d ${a.slice(6)}\n  t ${b.slice(6)}`)
}
await d.close(); await t.close()
