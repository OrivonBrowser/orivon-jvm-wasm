// gui.mjs fxsheet.mjs: every control of JavaFX drawn on both sides, compared picture by picture.
import { writeFileSync, mkdirSync } from 'node:fs'
import { createRequire } from 'node:module'
import { Desktop, Tab, OUT, FX } from './gui.mjs'
const { PNG } = createRequire(`${process.env.ORIVON}/package.json`)('pngjs')
const out = `${OUT}/fxsheet`; mkdirSync(out, { recursive: true })
async function go (S) {
  const s = S === Desktop ? await S.start('Fx', FX) : await S.start('Fx')
  const ready = await s.line(120); await s.send('sheet'); await s.line(400); const err = await s.errors(); await s.close(); return { ready, cells: new Map(s.cells), err }
}
const d = await go(Desktop); const t = await go(Tab)
console.log(d.ready.slice(0, 30), t.ready.slice(0, 30)); console.log('desktop err:', d.err.slice(0, 1200)); console.log('tab err:', t.err.slice(0, 2500))
for (const [n, b] of d.cells) {
  const c = t.cells.get(n)
  if (b.startsWith('FAIL') || !c || c.startsWith('FAIL')) { console.log(n, 'desktop', b.slice(0, 120), '| tab', c?.slice(0, 250)); continue }
  const A = PNG.sync.read(Buffer.from(b, 'base64')), B = PNG.sync.read(Buffer.from(c, 'base64'))
  writeFileSync(`${out}/${n}.d.png`, PNG.sync.write(A)); writeFileSync(`${out}/${n}.t.png`, PNG.sync.write(B))
  if (A.width !== B.width || A.height !== B.height) { console.log(n, 'SIZE', A.width, A.height, B.width, B.height); continue }
  let count = 0, big = 0, max = 0
  for (let i = 0; i < A.data.length; i += 4) { const e = Math.max(...[0, 1, 2].map((k) => Math.abs(A.data[i + k] - B.data[i + k]))); if (e) count++; if (e > 16) big++; max = Math.max(max, e) }
  console.log(n, count === 0 ? 'identical' : `differ ${count} px (${big} by >16, max ${max}) of ${A.width * A.height}`)
}
