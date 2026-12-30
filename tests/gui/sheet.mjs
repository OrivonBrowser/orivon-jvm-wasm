// sheet.mjs <laf class> <name>: every component painted on desktop and in the tab, compared cell by cell.
import { writeFileSync, mkdirSync } from 'node:fs'
import { Desktop, Tab, OUT } from './gui.mjs'
import { createRequire } from 'node:module'
const { PNG } = createRequire(`${process.env.ORIVON}/package.json`)('pngjs')
const decode = (b) => { const p = PNG.sync.read(b); return { width: p.width, height: p.height, rgba: p.data } }
const encode = (i) => PNG.sync.write(Object.assign(new PNG({ width: i.width, height: i.height }), { data: Buffer.from(i.rgba) }))
const [laf, name] = process.argv.slice(2)
const out = `${OUT}/sheet/${name}`; mkdirSync(out, { recursive: true })
async function sheet (Side) {
  const s = await Side.start('Gallery', [`-Dswing.defaultlaf=${laf}`])
  const ready = await s.line(120)
  await s.send('sheet'); await s.line(300)
  const err = await s.errors(); await s.close()
  return { ready, cells: new Map(s.cells), err }
}
const d = await sheet(Desktop), t = await sheet(Tab)
console.log(d.ready.slice(0, 40), '|', t.ready.slice(0, 40))
console.log('desktop err:', d.err.slice(0, 600)); console.log('tab err:', t.err.slice(0, 600))
const rows = []
for (const [n, b] of d.cells) {
  const c = t.cells.get(n)
  if (b.startsWith('FAIL') || !c || c.startsWith('FAIL')) { rows.push([n, `desktop ${b.slice(0, 80)} | tab ${c?.slice(0, 200)}`]); continue }
  const A = decode(Buffer.from(b, 'base64')), B = decode(Buffer.from(c, 'base64'))
  writeFileSync(`${out}/${n}.d.png`, encode(A)); writeFileSync(`${out}/${n}.t.png`, encode(B))
  if (A.width !== B.width || A.height !== B.height) { rows.push([n, `SIZE ${A.width}x${A.height} tab ${B.width}x${B.height}`]); continue }
  let count = 0, big = 0, max = 0
  for (let i = 0; i < A.rgba.length; i += 4) { const e = Math.max(Math.abs(A.rgba[i] - B.rgba[i]), Math.abs(A.rgba[i + 1] - B.rgba[i + 1]), Math.abs(A.rgba[i + 2] - B.rgba[i + 2])); if (e) count++; if (e > 40) big++; max = Math.max(max, e) }
  rows.push([n, count === 0 ? 'identical' : `differ ${count} px (${big} by >40, max ${max}) of ${A.width * A.height}`])
}
for (const r of rows) console.log(r.join('  '))
writeFileSync(`${out}/rows.json`, JSON.stringify(rows))
