// @ts-check
// orivon-jvm-wasm as a plugin of orivon-sdk. `setup` asks for what Java needs and answers the imports that start it;
// `build` reads Java's files and the project's jars, ships each with its SHA-256, and writes the data of the site into
// those imports and into site.json, which the page of a project with no code reads.
import { existsSync, readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { readDist, sha256 } from './dist.js'
import { checkProgram, imageOf } from './checks.js'
import { hint, problem } from './findings.js'
import { findFiles, findJars, findLibraries } from './jars.js'
import { writeModules } from './modules.js'
import { manifestOf, readSettings } from './settings.js'
import { slim } from './slim.js'

const APP_FILES = 'app'
const LIB = '/usr/lib'
/** The plugin's own licence, which every site carries. */
const LICENCE = fileURLToPath(new URL('./LICENSE', import.meta.url))

/** What a project says and ships, and what is wrong with it: what `check` says and `build` stops at. */
function judge (app, settings) {
  const { dist, findings: distFindings } = readDist(app.env)
  const { jars, findings: jarFindings } = findJars(app.dir, settings, app.sources())
  const { read, writable, findings: fileFindings } = findFiles(app.dir, settings, jars)
  const { libraries, findings: libraryFindings } = findLibraries(app.dir, settings)
  const findings = [...distFindings, ...jarFindings, ...fileFindings, ...libraryFindings, ...checkProgram(jars, settings, imageOf(dist))]
  if (!existsSync(LICENCE)) findings.push(problem('orivon-jvm-wasm', 'the package has no LICENSE, which the site carries: install it again'))
  if (dist !== undefined && libraries.length > 0 && dist.pic === undefined) findings.push(problem('package.json', '"orivon-jvm".nativeLibraries needs the program that loads libraries, and this package of Java holds none'))
  return { dist, jars, read, writable, libraries, findings }
}

async function build (app, settings) {
  const { dist, jars, read, writable, libraries, findings } = judge(app, settings)
  if (dist === undefined || findings.some((one) => one.level === 'problem')) return { findings }

  const java = slim(dist, jars, settings, app.scratch)
  findings.push(...java.findings)
  if (java.findings.some((one) => one.level === 'problem')) return { findings }
  const files = Object.fromEntries(java.copies)
  const ship = (path, url, file) => {
    files[url] = file
    return { path, url, sha256: sha256(readFileSync(file)) }
  }
  const own = (one) => ship(one.path, `${APP_FILES}/${one.path}`, one.file)
  const listed = jars.map(own)
  const others = read.map(own)
  const changed = writable.map(own)
  const built = libraries.map((one) => ship(`${LIB}/${one.name}`, `lib/${one.name}`, one.file))
  const at = (one) => ({ ...one, url: `${app.address}${one.url.split('/').map(encodeURIComponent).join('/')}` })
  const released = dist.copies.get(dist.files.find((one) => one.path === `${dist.home}/release`)?.url ?? '')
  const data = {
    version: dist.version,
    home: dist.home,
    appPath: app.appPath,
    // What an app that looks for Java reads of it (runtime/home.js).
    ...(released === undefined ? {} : { release: readFileSync(released, 'utf8') }),
    program: at(libraries.length > 0 ? dist.pic : dist.program),
    files: [...java.files, ...built].map(at),
    jars: listed.map(at),
    ...(others.length === 0 ? {} : { read: others.map(at) }),
    ...(changed.length === 0 ? {} : { writable: changed.map(at) }),
    ...(settings.show === undefined ? {} : { show: settings.show }),
    ...(settings.vmArgs === undefined ? {} : { vmArgs: settings.vmArgs })
  }
  writeModules(app.scratch, data)
  const site = { ...data, ...(settings.jar === undefined ? (listed.length === 1 ? { jar: listed[0].path } : {}) : { jar: settings.jar.replace(/^\.\//, '') }), args: settings.args ?? [], ...(settings.single === true ? { single: true } : {}) }
  files['site.json'] = Buffer.from(`${JSON.stringify(site, null, 2)}\n`)
  // The GPL's and the plugin's words go with the program, in every site.
  files['THIRD-PARTY-NOTICES'] = dist.notices
  files['SOURCE.txt'] = dist.source
  files['LICENSE.orivon-jvm-wasm.txt'] = LICENCE
  // The program that loads libraries takes the other one's place, and only one of them ships.
  if (libraries.length > 0) delete files[dist.program.url]
  else if (dist.pic !== undefined) delete files[dist.pic.url]
  files['jdk.json'] = Buffer.from(`${JSON.stringify({ version: dist.version, home: dist.home, program: libraries.length > 0 ? dist.pic : dist.program, files: java.files }, null, 2)}\n`)
  const counted = [['read', others.length], ['writable', changed.length], ['library', built.length]].filter(([, count]) => count > 0)
  const more = counted.map(([what, count]) => `; ${what} files: ${String(count)}`).join('')
  findings.push(hint(app.address.slice(1), `Java ${dist.version} with ${String(jars.length)} jar${jars.length === 1 ? '' : 's'}: ${jars.map((jar) => jar.path).join(', ')}${more}`))
  return { files, findings }
}

/** @type {{ api: 1, setup: (app: any) => object }} */
const plugin = {
  api: 1,
  setup (app) {
    const { settings, findings } = readSettings(app.dir, app.options)
    const modules = writeModules(app.scratch, null)
    // `check` runs no build: the jars are judged here, so that nothing is first learned in the tab.
    if (app.mode === 'check') findings.push(...judge(app, settings).findings)
    return {
      imports: { 'orivon-jvm-wasm': modules.java },
      wraps: { child_process: modules.childProcess },
      manifest: manifestOf(settings),
      findings,
      build: async () => (findings.some((one) => one.level === 'problem') ? { findings: [] } : await build(app, settings))
    }
  }
}

export default plugin
