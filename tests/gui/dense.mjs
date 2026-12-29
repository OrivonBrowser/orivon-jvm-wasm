// gui.mjs dense.mjs: Java's scale and where a click lands when the page's pixels are 1, 1.25, 2 and 3 of the screen's.
import { Tab, rpc, sleep, OUT } from './gui.mjs'
const scale = (s) => rpc(`const cdp = c.state.cdp ??= await c.view.context().newCDPSession(c.view); await cdp.send('Emulation.setDeviceMetricsOverride', { width: 900 + ${s} % 1 * 0, height: 700, deviceScaleFactor: ${s}, mobile: false }); return 1`)
const t = await Tab.start('Dense'); await t.line(120); await sleep(1500)
for (const s of [1, 1.25, 2, 3, 1]) {
  await scale(s); await sleep(2500)
  const st = await t.cmd('s')
  const info = await rpc(`const w = c.view.locator('.orv-window').first(); const b = await w.boundingBox(); const r = await c.view.evaluate(() => { const c = document.querySelector('.orv-window canvas'); return [c.width, c.height, c.getBoundingClientRect().width, c.getBoundingClientRect().height, devicePixelRatio] }); await c.view.mouse.click(b.x + 4 + 165, b.y + 28 + 50); const sh = await c.state.cdp.send('Page.captureScreenshot', { clip: { x: 0, y: 0, width: 340, height: 180, scale: 1 } }); c.fs.writeFileSync('${OUT}/out/dense-${s}.png', Buffer.from(sh.data, 'base64')); return r`)
  await sleep(700); await t.pump(); const pressed = /STATE pressed/.test(t.buffer); t.buffer = ''
  console.log('dpr', s, st, 'canvas', info.join(), 'click', pressed)
}
await rpc(`await c.state.cdp.send('Emulation.clearDeviceMetricsOverride'); return 1`)
console.log(await t.errors()); await t.close()
