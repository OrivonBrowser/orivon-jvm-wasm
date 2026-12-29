// gui.mjs clip.mjs: the clipboard between Java, the page and other programs, on both sides.
import { Desktop, Tab, rpc, sleep } from './gui.mjs'
const d = await Desktop.start('Clip'), t = await Tab.start('Clip')
await d.line(60); await t.line(120); await sleep(1500)
const both = async (cmd) => console.log(cmd, '| d', (await d.cmd(cmd)).slice(0, 200), '| t', (await t.cmd(cmd)).slice(0, 200))
await both('set plain caf\u00e9 \u{1F600}\\nline two'); await both('get')
const pageRead = () => rpc(`return await c.app.evaluate(({ clipboard }) => clipboard.readText())`)
console.log('page clipboard after Java set:', JSON.stringify(await pageRead()))
await both('selall'); await rpc(`await c.view.keyboard.press('Control+c'); return 1`); await d.cmd('act').catch?.(() => {}); await sleep(500)
console.log('page clipboard after Ctrl+C:', JSON.stringify(await pageRead()))
await rpc(`await c.app.evaluate(({ clipboard }) => clipboard.writeText('from outside \\u00e9')); return 1`)
console.log('before paste', (await t.cmd('get')).slice(0, 200))
await rpc(`const b = await c.view.locator('.orv-window canvas').first().boundingBox(); await c.view.mouse.click(b.x+4+80, b.y+28+52); await c.view.keyboard.press('Control+v'); return 1`); await sleep(800)
console.log('after ctrl+v', await t.cmd('get'), await t.cmd('state'))
await both('img'); await both('custom')
await both('state')
for (const [label, from, to] of [['text field to text field', [40, 22], [60, 52]], ['list to list', [30, 88], [150, 120]]]) {
  if (label.startsWith('text')) { await both('selall'); }
  await d.cmd(`drag ${from.join(' ')} ${to.join(' ')}`)
  await rpc(`const b = await c.view.locator('.orv-window canvas').first().boundingBox(); const m = c.view.mouse; await m.move(b.x+4+${from[0]}, b.y+28+${from[1]}); await m.down(); await m.move(b.x+4+${to[0]}, b.y+28+${to[1]}, { steps: 10 }); await m.up(); return 1`); await sleep(1000)
  console.log('drag', label); await both('state')
}
console.log(await t.errors()); await d.close(); await t.close()
