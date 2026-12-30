// Writes the npm folder of orivon-jvm-wasm from `plugin/` and a built `dist/` (INTERFACES J3): node packaging/make.mjs
// [--dist <folder>] [--out <folder>] [--without-pic]. It publishes nothing. The folder holds, beside the program, the source of what is
// GPL: the patches and the port as they stand here, with the pins of what they change.
import { cpSync, existsSync, mkdirSync, readdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { basename, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { parseArgs } from 'node:util'
import { DIST_ENV, readDist } from '../plugin/dist.js'

const ROOT = fileURLToPath(new URL('..', import.meta.url))
// Every file of the plugin but its tests and what a developer keeps in a checkout.
const PLUGIN_FILES = readdirSync(join(ROOT, 'plugin')).filter((name) => name.endsWith('.js') || ['package.json', 'README.md', 'CHANGELOG.md', 'runtime', 'pages'].includes(name))

/** Scripts a build does not run: they carry a build from one machine to another, and write a patch down. */
const OWN_TOOLS = ['kit.sh', 'save-patch.sh']

const { values } = parseArgs({ options: { 'without-pic': { type: 'boolean', default: false },  dist: { type: 'string', default: join(ROOT, 'dist') }, out: { type: 'string', default: join(ROOT, 'packaging/out') } } })
const { dist, findings } = readDist({ [DIST_ENV]: resolve(values.dist) })
for (const finding of findings) process.stderr.write(`${finding.level}: ${finding.file}: ${finding.what}\n`)
if (dist === undefined) {
  process.stderr.write('No package: a release needs every file of dist/, its THIRD-PARTY-NOTICES and its SOURCE.txt.\n')
  process.exit(1)
}

if (dist.pic === undefined && !values['without-pic']) {
  process.stderr.write('No package: there is no java-pic.wasm, which a site with libraries of its own starts (DIST_PIC=yes scripts/dist.sh; --without-pic leaves it out).\n')
  process.exit(1)
}

const out = resolve(values.out)
rmSync(out, { recursive: true, force: true })
mkdirSync(join(out, 'dist'), { recursive: true })
for (const name of PLUGIN_FILES) cpSync(join(ROOT, 'plugin', name), join(out, name), { recursive: true })
for (const [url, file] of dist.copies) cpSync(file, join(out, 'dist', url))
cpSync(join(dist.dir, 'jdk.json'), join(out, 'dist/jdk.json'))
cpSync(dist.notices, join(out, 'dist/THIRD-PARTY-NOTICES'))
cpSync(dist.source, join(out, 'dist/SOURCE.txt'))
for (const name of ['LICENSE', 'LICENSE.GPL-2.0-CE']) cpSync(join(ROOT, name), join(out, name))
for (const name of ['patches', 'port', 'scripts', 'deps.json', 'notes/jni.md', 'LICENSE.GPL-2.0-CE']) {
  if (existsSync(join(ROOT, name))) cpSync(join(ROOT, name), join(out, 'source', name), { recursive: true, filter: (from) => !OWN_TOOLS.includes(basename(from)) })
}

const source = readFileSync(dist.source, 'utf8')
writeFileSync(join(out, 'SOURCE.txt'), `${source}
In this package the program is in dist/, and source/ holds the folders of orivon-jvm-wasm named in point 1. OpenJDK is a
trademark of Oracle. This project is not connected with Oracle.
`)
writeFileSync(join(out, 'THIRD-PARTY-NOTICES'), readFileSync(dist.notices))
if (source.includes('not committed')) process.stderr.write('warning: the program was built from changes that are not committed: commit and build again before a release\n')
if (JSON.parse(readFileSync(join(ROOT, 'deps.json'), 'utf8')).kit.sourceChecked !== true) process.stderr.write('warning: deps.json: the address of the compiler kit\'s source is not checked against the kit (notes/licences.md): no release before it is\n')
process.stdout.write(`${out}: Java ${dist.version}, ${String(dist.copies.size)} files. Nothing is published.\n`)
