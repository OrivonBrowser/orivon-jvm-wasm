// montage.mjs <out.png> <pairs...>: rows of "desktop | tab | difference in red", scaled 2x where small.
import { readFileSync, writeFileSync } from 'node:fs'
import { createRequire } from 'node:module'
const { PNG } = createRequire(`${process.env.ORIVON}/package.json`)('pngjs')
const [out, ...pairs] = process.argv.slice(2)
const Z = Number(process.env.Z ?? 2)
const rows = pairs.map((p) => { const [a, b] = p.split(',').map((f) => PNG.sync.read(readFileSync(f))); return [a, b] })
const W = Math.max(...rows.map(([a, b]) => a.width + b.width + Math.max(a.width, b.width))) + 8
const H = rows.reduce((s, [a, b]) => s + Math.max(a.height, b.height) + 4, 0)
const img = new PNG({ width: W * Z, height: H * Z }); img.data.fill(0); for (let i = 3; i < img.data.length; i += 4) img.data[i] = 255
const put = (x, y, r, g, b) => { for (let j = 0; j < Z; j++) for (let k = 0; k < Z; k++) { const o = ((y * Z + j) * img.width + x * Z + k) * 4; img.data[o] = r; img.data[o + 1] = g; img.data[o + 2] = b } }
let top = 0
for (const [a, b] of rows) {
  const w = a.width
  for (const [s, dx] of [[a, 0], [b, w + 4]]) for (let y = 0; y < s.height; y++) for (let x = 0; x < s.width; x++) { const i = (y * s.width + x) * 4; put(dx + x, top + y, s.data[i], s.data[i + 1], s.data[i + 2]) }
  for (let y = 0; y < Math.min(a.height, b.height); y++) for (let x = 0; x < Math.min(a.width, b.width); x++) { const i = (y * a.width + x) * 4, k = (y * b.width + x) * 4; const e = Math.max(...[0, 1, 2].map((c) => Math.abs(a.data[i + c] - b.data[k + c]))); put(w + b.width + 8 + x, top + y, e ? 255 : a.data[i] / 3 + 170, e ? 0 : a.data[i + 1] / 3 + 170, e ? 0 : a.data[i + 2] / 3 + 170) }
  top += Math.max(a.height, b.height) + 4
}
writeFileSync(out, PNG.sync.write(img))
