// run.mjs <Class> [vm...] (GUI_FX=1 for a program of JavaFX): one program on both sides, output printed.
import { Desktop, Tab, FX } from './gui.mjs'
const [main, ...vm] = process.argv.slice(2)
for (const Side of process.env.ONLY === 'tab' ? [Tab] : process.env.ONLY === 'desk' ? [Desktop] : [Desktop, Tab]) {
  const s = await Side.start(main, process.env.GUI_FX && Side === Desktop ? [...FX, ...vm] : vm)
  const end = Date.now() + 1000 * Number(process.env.T ?? 60)
  while (!s.dead && Date.now() < end) await s.pump()
  console.log(`--- ${Side.name}${s.dead ? ` ended ${s.code} ${s.error ?? ''}` : ' still running'}\n${(s.other ?? '') + s.buffer}${(await s.errors()).slice(0, 3000)}`)
  await s.close?.()
}
