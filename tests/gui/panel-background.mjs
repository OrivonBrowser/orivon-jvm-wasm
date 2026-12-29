// gui.mjs panel-background.mjs [vm...]: how often of 8 starts the background of an AWT Panel stays unpainted.
import { Desktop, Tab, rpc, sleep } from './gui.mjs'
const vm = process.argv.slice(2)
for (const set of ['panel', 'panel,label', 'label,panel']) { let white = 0
  for (let i = 0; i < 8; i++) { const t = await Tab.start('Panel3', vm, { args: [set] }); await t.line(120); await sleep(1500)
    const r = await rpc(`return await c.view.evaluate(() => [...[...document.querySelectorAll('.orv-window canvas')].pop().getContext('2d').getImageData(15,335,1,1).data].join())`); if (r.startsWith('255')) white++; await t.close() }
  console.log(set, vm.join(), 'unpainted', white, 'of 8') }
