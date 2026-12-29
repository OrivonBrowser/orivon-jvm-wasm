// interact.mjs [-Dswing...] [--only a,b]: the actions of each item on both sides; the states must be equal.
import { Desktop, Tab, rpc, sleep, OUT } from './gui.mjs'
import { tabAct } from './act.mjs'
const args = process.argv.slice(2)
const only = args.includes('--only') ? args.splice(args.indexOf('--only'), 2)[1].split(',') : null
const vm = args
export async function runItem (d, t, name, out) {
  const acts = (await d.cmd(`open ${name}`)).slice(3).split('\t').filter(Boolean)
  await t.cmd(`open ${name}`)
  await sleep(300)
  const steps = []
  for (const act of acts) {
    if (act === 'snapwin') { await rpc(`await c.view.screenshot({ path: '${OUT}/out/${name}.png', clip: { x: 0, y: 0, width: 900, height: 620 } }); return 1`); continue }
    await d.cmd(`act - ${act}`)
    await tabAct(t, name, act)
    const a = await d.cmd('state'), b = await t.cmd('state')
    steps.push([act, a, b])
    if (a !== b) break
  }
  if (!acts.filter((a) => a !== 'snapwin').length) { const a = await d.cmd('state'), b = await t.cmd('state'); steps.push(['-', a, b]) }
  return steps
}

const d = await Desktop.start('Gallery', vm), t = await Tab.start('Gallery', vm)
const names = (await d.line(120)).split(' ').slice(2).join(' ').split(','); await t.line(120)
for (const name of only ?? names) {
  try {
    const steps = await runItem(d, t, name)
    const bad = steps.find(([, a, b]) => a !== b)
    console.log(bad ? `DIFF ${name} after "${bad[0]}" (step ${steps.indexOf(bad) + 1})\n   desktop: ${bad[1].slice(0, 300)}\n   tab:     ${bad[2].slice(0, 300)}` : `same ${name} (${steps.length} steps) ${steps.at(-1)?.[1].slice(0, 110)}`)
  } catch (e) { console.log(`ERR ${name} ${e.message.slice(0, 600)}`) }
}
console.log('desktop err:', (await d.errors()).slice(0, 400)); console.log('tab err:', (await t.errors()).slice(0, 1500))
await d.close(); await t.close()
