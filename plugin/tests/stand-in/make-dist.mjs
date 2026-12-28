// Writes a folder of INTERFACES J3 with the stand-in for Java in it: node make-dist.mjs <out folder>. The kit's
// orivon-cc compiles it (KIT, or on PATH).
import { execFileSync } from 'node:child_process'
import { createHash, randomBytes } from 'node:crypto'
import { copyFileSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { gzipSync } from 'node:zlib'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

export function makeDist (out, kit = process.env.KIT) {
  const source = fileURLToPath(new URL('./java.c', import.meta.url))
  mkdirSync(join(out, 'jdk/lib'), { recursive: true })
  execFileSync(kit === undefined ? 'orivon-cc' : join(kit, 'bin/orivon-cc'), ['-O1', source, '-o', join(out, 'java.wasm')], { stdio: 'inherit' })
  copyFileSync(join(out, 'java.wasm'), join(out, 'jspawnhelper.wasm'))
  const modules = randomBytes(1 << 20)
  writeFileSync(join(out, 'jdk/lib/modules.gz'), gzipSync(modules))
  writeFileSync(join(out, 'THIRD-PARTY-NOTICES'), 'The stand-in of orivon-jvm-wasm, MIT.\n')
  writeFileSync(join(out, 'SOURCE.txt'), 'The stand-in is plugin/tests/stand-in/java.c of orivon-jvm-wasm.\n')
  const sha256 = (file) => createHash('sha256').update(typeof file === 'string' ? readFileSync(join(out, file)) : file).digest('hex')
  const home = '/usr/lib/jvm/orivon'
  writeFileSync(join(out, 'jdk.json'), `${JSON.stringify({ version: '27.0.0-stand-in', home, program: { url: 'java.wasm', sha256: sha256('java.wasm') }, files: [{ path: `${home}/lib/modules`, url: 'jdk/lib/modules.gz', gzip: true, sha256: sha256(modules) }] }, null, 2)}\n`)
  return out
}

if (process.argv[1] === fileURLToPath(import.meta.url)) makeDist(process.argv[2])
