// slim.mjs <folder> <name>...: for programs of gen.py's folder, each with its app.jar: the Java the plugin would ship with it, in <name>/home-image, and
// what its checks say, in facts.json. DIST: a built dist/.
import { mkdirSync, rmSync, writeFileSync, readFileSync } from 'node:fs'
import { join, dirname } from 'node:path'
import { gunzipSync } from 'node:zlib'
import { readDist } from '../../../plugin/dist.js'
import { slim } from '../../../plugin/slim.js'
import { checkProgram, imageOf } from '../../../plugin/checks.js'

const { dist } = readDist({ ORIVON_JVM_DIST: process.env.DIST })
const [folder, ...names] = process.argv.slice(2)
for (const n of names) {
  const dir = join(folder, 'j', n)
  const jars = [{ path: 'app.jar', file: join(dir, 'app.jar') }]
  const made = slim(dist, jars, {}, join(dir, 'scratch'))
  const home = join(dir, 'home-image')
  rmSync(home, { recursive: true, force: true })
  for (const f of made.files) {
    const rel = f.path.slice(dist.home.length + 1)
    let bytes = readFileSync(made.copies.get(f.url))
    if (f.gzip) bytes = gunzipSync(bytes)
    mkdirSync(dirname(join(home, rel)), { recursive: true })
    writeFileSync(join(home, rel), bytes)
  }
  const found = checkProgram(jars, {}, imageOf(dist)).filter((x) => x.level !== 'hint').map((x) => `${x.level}: ${x.what.slice(0, 150)}`)
  writeFileSync(join(dir, 'facts.json'), JSON.stringify({ modules: made.findings[0]?.what.match(/\(([^)]*)\)/)?.[1], found }))
}
