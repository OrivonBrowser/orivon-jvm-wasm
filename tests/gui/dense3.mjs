// gui.mjs dense3.mjs: the same when the visitor zooms the page.
import { Tab, rpc, sleep, OUT } from './gui.mjs'
const zoom = async (z) => rpc(`await c.app.evaluate(({ webContents }, z) => { for (const w of webContents.getAllWebContents()) if (w.getURL().startsWith('${await rpc('return c.url')}')) w.setZoomFactor(z) }, ${z}); return 1`)
const t = await Tab.start('Dense'); await t.line(120); await sleep(1500)
for (const z of [1.25, 2, 3, 0.5, 1]) {
  await zoom(z); await sleep(3000)
  const st = await t.cmd('s')
  const r = await rpc(`const r = await c.view.evaluate(() => { const c = document.querySelector('.orv-window canvas'), b = c.getBoundingClientRect(); return [c.width, c.height, b.width, b.height, devicePixelRatio] }); const png = await c.app.evaluate(async ({ webContents }) => { const w = webContents.getAllWebContents().find((w) => w.getURL().startsWith('${await rpc('return c.url')}')); return (await w.capturePage({ x: 0, y: 0, width: 340, height: 180 })).toPNG().toString('base64') }); c.fs.writeFileSync('${OUT}/out/zoom-${z}.png', Buffer.from(png, 'base64')); return r`)
  console.log('zoom', z, st, 'canvas', r.join())
}
await t.close()
