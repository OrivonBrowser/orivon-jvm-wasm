// Makes the sites the browser's test opens, each as a developer does: a project, `npm i -D` of the packages, `npx orivon-sdk build`
// and `check`. node tests/site/build.mjs <out folder> <name>... (all of them without a name)
//
//   PACKAGES       the packages to install, split at spaces: tarballs of orivon-jvm-wasm (packaging/make.mjs, then npm pack), of
//                  orivon-sdk's packages and of orivon-shim, or names npm knows
//   DESKTOP_JAVA   makes the jars
//   PORT           what the program of the site `page` serves on (27657)
//
// <out>/sites.json says what each is: { "<name>": { "folder": ..., "port"?: ... } }.
import { execFileSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { cpSync, existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const HERE = fileURLToPath(new URL('.', import.meta.url))
const out = resolve(process.argv[2] ?? '')
const { DESKTOP_JAVA, PACKAGES, PORT = '27657' } = process.env
if (process.argv[2] === undefined || DESKTOP_JAVA === undefined || PACKAGES === undefined) { console.error('usage: PACKAGES=... DESKTOP_JAVA=... build.mjs <out folder> [<name>...]'); process.exit(2) }
const { JAVA_TOOL_OPTIONS, _JAVA_OPTIONS, JDK_JAVA_OPTIONS, ...env } = process.env
const run = (command, args, cwd) => execFileSync(command, args, { cwd, env, stdio: ['ignore', 'inherit', 'inherit'] })

/** `<folder>/<name>` holding the classes of `source`, with `main` as its main class, or none. */
function jar (folder, name, source, main) {
  const classes = join(out, 'classes', name)
  rmSync(classes, { recursive: true, force: true })
  mkdirSync(classes, { recursive: true })
  run(join(DESKTOP_JAVA, 'bin/javac'), ['--release', '17', '-d', classes, source])
  run(join(DESKTOP_JAVA, 'bin/jar'), ['--create', '--file', join(folder, name), ...(main === undefined ? [] : ['--main-class', main]), '--date', '2026-01-01T00:00:00Z', '-C', classes, '.'])
}
const site = (folder) => { jar(folder, 'site.jar', join(HERE, 'Main.java'), 'Main') }

/** The built site's jar with no Main-Class, under the SHA-256 the page asks it by. */
function withoutMainClass (folder, built) {
  const plugin = join(folder, built, 'orivon-plugins/orivon-jvm-wasm')
  const at = join(plugin, 'app/nomain.jar')
  const sha = () => createHash('sha256').update(readFileSync(at)).digest('hex')
  const before = sha()
  jar(join(plugin, 'app'), 'nomain.jar', join(HERE, 'Main.java'))
  const list = join(plugin, 'site.json')
  writeFileSync(list, readFileSync(list, 'utf8').replaceAll(before, sha()))
}

const SITES = {
  console: { jvm: { jar: 'site.jar', show: 'console', args: ['talk'] }, make: site },
  page: { jvm: { jar: 'tab.jar', show: `http://localhost:${PORT}/`, args: ['serve', PORT] }, port: Number(PORT), make: (folder) => { jar(folder, 'tab.jar', join(HERE, '../jars/tab/Main.java'), 'Main') } },
  window: { jvm: { jar: 'counter.jar', show: 'window' }, make: (folder) => { jar(folder, 'counter.jar', join(HERE, 'Counter.java'), 'Counter') } },
  // The build refuses a jar with no Main-Class, and this site is for what the page says when Java itself fails: it is built
  // with one, and the jar is changed afterwards.
  broken: { jvm: { jar: 'nomain.jar', show: 'console' }, make: (folder) => { jar(folder, 'nomain.jar', join(HERE, 'Main.java'), 'Main') }, after: withoutMainClass },
  code: {
    files: { 'orivon.json': { id: 'org.example.java-code', name: 'Java from code', framework: 'html' } },
    make (folder) { cpSync(join(HERE, 'code'), folder, { recursive: true }); site(folder); jar(folder, 'nomain.jar', join(HERE, 'Main.java')) }
  },
  electron: {
    built: 'dist-orivon',
    files: { 'orivon.json': { id: 'org.example.java-app', name: 'Java in an app', electron: { main: 'main.js', preload: 'preload.js', page: 'index.html' } } },
    make (folder) { cpSync(join(HERE, 'electron'), folder, { recursive: true }); site(folder) }
  }
}

const names = process.argv.length > 3 ? process.argv.slice(3) : Object.keys(SITES)
const listed = join(out, 'sites.json')
const made = existsSync(listed) ? JSON.parse(readFileSync(listed, 'utf8')) : {}
for (const name of names) {
  const { jvm, files = {}, make, after, port, built = 'dist' } = SITES[name]
  const folder = join(out, name)
  rmSync(folder, { recursive: true, force: true })
  mkdirSync(folder, { recursive: true })
  writeFileSync(join(folder, 'package.json'), `${JSON.stringify({ name: `java-${name}`, version: '1.0.0', private: true, ...(jvm === undefined ? {} : { 'orivon-jvm': jvm }) }, null, 2)}\n`)
  for (const [file, content] of Object.entries(files)) writeFileSync(join(folder, file), `${JSON.stringify(content, null, 2)}\n`)
  make(folder)
  console.log(`\n== ${name}`)
  run('npm', ['i', '-D', '--no-audit', '--no-fund', ...PACKAGES.split(' ').filter(Boolean)], folder)
  run('npx', ['orivon-sdk', 'build'], folder)
  run('npx', ['orivon-sdk', 'check'], folder)
  after?.(folder, built)
  made[name] = { folder: join(folder, built), ...(port === undefined ? {} : { port }) }
  writeFileSync(listed, `${JSON.stringify(made, null, 2)}\n`)
}
