// gui.mjs fxinteract.mjs: JavaFX's controls used on both sides; the states must be equal.
import { Desktop, Tab, rpc, sleep, FX } from './gui.mjs'
import { tabAct } from './act.mjs'
const only = process.argv[2]?.split(',')
const d = await Desktop.start('Fx', FX)
const t = await Tab.start('Fx')
const names = (await d.line(120)).slice(6).split(','); await t.line(120)
for (const name of only ?? names) {
  try {
    const acts = (await d.cmd(`open ${name}`)).slice(3).split('\t').filter(Boolean)
    await t.cmd(`open ${name}`); await sleep(400)
    let bad, n = 0, last
    if (!acts.length) { const a = await d.cmd('state'), b = await t.cmd('state'); if (a !== b) bad = ['-', a, b]; last = a }
    for (const act of acts) {
      n++; await d.cmd(`act - ${act}`); await tabAct(t, 'Fx', act)
      const a = await d.cmd('state'), b = await t.cmd('state'); last = a
      if (a !== b) { bad = [act, a, b]; break }
    }
    console.log(bad ? `DIFF ${name} after "${bad[0]}" (step ${n})\n   desktop: ${bad[1].slice(0, 260)}\n   tab:     ${bad[2].slice(0, 260)}` : `same ${name} (${n} steps) ${last.slice(0, 120)}`)
  } catch (e) { console.log(`ERR ${name} ${e.message.slice(0, 500)}`); if (t.dead || d.dead) break }
}
console.log('tab err:', (await t.errors()).slice(0, 3000)); await d.close(); await t.close()
