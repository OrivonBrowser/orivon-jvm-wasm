// gui.mjs draw.mjs: the pictures Draw.java paints, compared pixel by pixel with those of desktop Java.
import { writeFileSync, mkdirSync } from 'node:fs'
import { createRequire } from 'node:module'
import { Desktop, Tab, OUT } from './gui.mjs'
const { PNG } = createRequire(`${process.env.ORIVON}/package.json`)('pngjs')
const main = process.argv[2] ?? 'Draw', vm = process.argv.slice(3); const out = `${OUT}/draw/${main}`; mkdirSync(out, { recursive: true })
async function go (S) { const s = await S.start(main, vm); await s.line(120); await s.line(300); const err = await s.errors(); await s.close(); return { cells: new Map(s.cells), err } }
const d = await go(Desktop), t = await go(Tab)
console.log('tab err:', t.err.slice(0, 800))
for (const [n, b] of d.cells) {
  const c = t.cells.get(n)
  if (b.startsWith('FAIL') || !c || c.startsWith('FAIL')) { console.log(n, 'desktop', b.slice(0, 120), '| tab', c?.slice(0, 250)); continue }
  const A = PNG.sync.read(Buffer.from(b, 'base64')), B = PNG.sync.read(Buffer.from(c, 'base64'))
  writeFileSync(`${out}/${n}.d.png`, PNG.sync.write(A)); writeFileSync(`${out}/${n}.t.png`, PNG.sync.write(B))
  let count = 0, big = 0, max = 0
  for (let i = 0; i < A.data.length; i += 4) { const e = Math.max(...[0, 1, 2].map((k) => Math.abs(A.data[i + k] - B.data[i + k]))); if (e) count++; if (e > 16) big++; max = Math.max(max, e) }
  console.log(n, count === 0 ? 'identical' : `differ ${count} px (${big} by >16, max ${max})`)
}
