// SPDX-License-Identifier: MIT
// Runs the programs with windows of tests/<area>/programs: starts each on Orivon's WASIX host with its windows at descriptor
// 3, lets <Name>.steps.mjs use them as a person would, and holds what they show to tests/<area>/pictures.
//
//   node --experimental-wasm-exnref tests/windows/run.mjs [--record] [--chrome | --tab] [--keep] [-v] <area>[/<Name>]...
//
//   JAVA_WASM, JAVA_HOME_IMAGE, SHIM, DESKTOP_JAVA   as for tests/run.sh
//   --chrome   in Chromium with the page's own windows.js and real input, in place of the user that Node plays
//   --tab      as --chrome, and Java runs in the page too: a site built by orivon-sdk (tab.mjs says what that needs)
//   --record   writes the pictures. They are the tests' word for what is right: look at each before it is kept
//
// A steps file exports `steps(desk, java)`, and may export `vm` (options for Java), `args`, `jars` (of tests/jars/lib),
// `main` or `jar` (what to start in place of the class <Name>), `screen` ({width, height, scale}), `seconds`, and
// `prepare(folder, desktop)`: puts files into the working folder (not with --tab); `desktop('javac', ...)` runs a tool of the desktop JDK.
// `tab = false`: it needs such files.
import { execFileSync } from 'node:child_process'
import { cpSync, existsSync, linkSync, mkdirSync, mkdtempSync, copyFileSync, readdirSync, rmSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { basename, dirname, join } from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { runOnHost } from '../../plugin/tests/windows/host.mjs'
import { ChromeDesk, NodeDesk } from './desk.mjs'

const TESTS = dirname(dirname(fileURLToPath(import.meta.url)))
const HOME = '/usr/lib/jvm/orivon'
const flags = new Set(process.argv.slice(2).filter((a) => a.startsWith('-')))
const wanted = process.argv.slice(2).filter((a) => !a.startsWith('-'))
const { JAVA_WASM, JAVA_HOME_IMAGE, DESKTOP_JAVA } = process.env
for (const name of ['JAVA_WASM', 'JAVA_HOME_IMAGE', 'SHIM', 'DESKTOP_JAVA']) if (!process.env[name]) { console.error(`${name} is not set`); process.exit(2) }
if (wanted.length === 0) { console.error('usage: run.mjs [--record] [--chrome | --tab] [--keep] [-v] <area>[/<Name>]...'); process.exit(2) }
const evidence = process.env.EVIDENCE ?? join(tmpdir(), 'java-windows-evidence')

const put = (from, to) => { mkdirSync(dirname(to), { recursive: true }); try { linkSync(from, to) } catch { copyFileSync(from, to) } }

/** Runs a tool of the desktop JDK. */
function desktop (tool, ...args) {
  const { JAVA_TOOL_OPTIONS, _JAVA_OPTIONS, ...env } = process.env
  execFileSync(join(DESKTOP_JAVA, 'bin', tool), args, { env, stdio: ['ignore', 'pipe', 'pipe'] })
}

function compile (area, jars, out) {
  const programs = join(TESTS, area, 'programs')
  const sources = readdirSync(programs).filter((f) => f.endsWith('.java')).map((f) => join(programs, f))
  if (sources.length === 0) return
  const { JAVA_TOOL_OPTIONS, _JAVA_OPTIONS, ...env } = process.env
  const modules = existsSync(join(TESTS, area, 'modules.sh')) ? execFileSync('bash', [join(TESTS, area, 'modules.sh')], { encoding: 'utf8', env }).trim().split('\n') : []
  try {
    execFileSync(join(DESKTOP_JAVA, 'bin/javac'), ['-nowarn', '-proc:none', '-encoding', 'UTF-8', ...modules, '-cp', jars.join(':') || '.', '-d', join(out, 'classes'), ...sources], { env, stdio: ['ignore', 'pipe', 'pipe'] })
  } catch (error) {
    throw new Error(`javac: ${error.stderr}`)
  }
  const files = join(TESTS, area, 'files')
  execFileSync(join(DESKTOP_JAVA, 'bin/jar'), ['--create', '--file', join(out, 'app.jar'), '-C', join(out, 'classes'), '.', ...(existsSync(files) ? ['-C', files, '.'] : [])], { env })
}

async function one (area, name, app) {
  const { steps, vm = [], args = [], jars = [], main = name, jar, screen = {}, seconds, prepare, tab: inTab = true } = await import(pathToFileURL(join(TESTS, area, 'programs', `${name}.steps.mjs`)).href)
  if (flags.has('--tab') && !inTab) { console.log(`  --   ${area}/${name}: not in the tab, it reads files of its working folder`); return undefined }
  const root = mkdtempSync(join(tmpdir(), 'java-windows-'))
  const options = { pictures: join(TESTS, area, 'pictures'), evidence: join(evidence, area), record: flags.has('--record'), ...screen, ...(seconds ? { seconds } : {}) }
  const lib = (each) => join(TESTS, 'jars/lib', each)
  const began = Date.now()
  let java, browser, desk
  try {
    if ([...jars, ...(jar ? [jar] : [])].some((each) => !existsSync(lib(each)))) execFileSync('sh', [join(TESTS, 'jars/fetch.sh'), 'windows.sha256'], { stdio: 'inherit' })
    if (flags.has('--tab')) {
      const started = join(root, 'started.jar')
      if (!jar) {
        copyFileSync(app, started)
        const { JAVA_TOOL_OPTIONS, _JAVA_OPTIONS, ...env } = process.env
        execFileSync(join(DESKTOP_JAVA, 'bin/jar'), ['--update', '--file', started, '--main-class', main], { env })
      }
      const { runInTab } = await import('./tab.mjs')
      const tab = await runInTab({ jar: jar ? lib(jar) : started, jars: jars.map(lib), vm, args, options })
      ;({ java, desk } = tab)
      browser = { get faults () { return tab.faults() }, close: tab.close }
    } else await onHost()
    return await use()
  } finally {
    java?.close()
    await browser?.close()
    await java?.ended.catch(() => {})
    if (flags.has('--keep')) console.log(`kept: ${root}`)
    else rmSync(root, { recursive: true, force: true })
  }

  async function onHost () {
    for (const folder of ['app', 'work', 'tmp', 'home']) mkdirSync(join(root, folder))
    cpSync(JAVA_HOME_IMAGE, join(root, HOME), { recursive: true })
    put(JAVA_WASM, join(root, HOME, 'bin/java'))
    const classPath = []
    if (existsSync(app)) { put(app, join(root, 'app/app.jar')); classPath.push('/app/app.jar') }
    for (const each of [...jars, ...(jar ? [jar] : [])]) { put(join(TESTS, 'jars/lib', each), join(root, 'app', each)); classPath.push(`/app/${each}`) }
    if (existsSync(join(TESTS, area, 'programs', `${name}.files`))) cpSync(join(TESTS, area, 'programs', `${name}.files`), join(root, 'work'), { recursive: true })
    prepare?.(join(root, 'work'), desktop)
    const show = flags.has('-v') ? (text) => process.stderr.write(text) : undefined
    java = await runOnHost(JAVA_WASM, [], ['ORIVON_JVM_WINDOWS=1', `JAVA_HOME=${HOME}`, 'HOME=/home', 'TMPDIR=/tmp', 'PWD=/work', 'LANG=C.UTF-8', 'TZ=UTC', `PATH=${HOME}/bin:/usr/bin:/bin`,
      ...(process.env.ORIVON_WASIX_STALL ? [`ORIVON_WASIX_STALL=${process.env.ORIVON_WASIX_STALL}`] : [])], {
      dir: root, cwd: '/work', path: `${HOME}/bin/java`, onOutput: show, onErrors: show, pid: 2,
      args: [`${HOME}/bin/java`, '-XX:+UseSerialGC', '-Xmx512m', '-Xss1m', '-XX:-UsePerfData', ...vm, ...(jar ? ['-jar', `/app/${jar}`] : ['-cp', classPath.join(':'), main]), ...args],
    })
    if (flags.has('--chrome')) {
      const { open } = await import('../../plugin/tests/windows/browser.mjs')
      browser = await open({ viewport: { width: screen.width ?? 1000, height: screen.height ?? 700 }, deviceScaleFactor: (screen.scale ?? 100) / 100 })
      desk = await ChromeDesk.beside(browser, java.stream, options)
    } else desk = new NodeDesk(java.stream, options)
  }

  async function use () {
    /** Until the program has printed this line. */
    java.printed = (line, limit) => desk.until(() => java.output().split('\n').includes(line), `the line "${line}"`, limit)
    java.exited = async (code = 0, limit = 60) => {
      const late = new Promise((resolve, reject) => setTimeout(() => reject(new Error(`Java did not end within ${limit} s`)), limit * 1000).unref())
      const result = await Promise.race([java.ended, late])
      if (result.code !== code) throw new Error(`Java ended with ${result.code ?? result.signal}, not ${code}`)
    }
    try {
      await steps(desk, java)
      if (browser?.faults.length) throw new Error(`the page: ${browser.faults.join('\n')}`)
      const wrong = java.errors().split('\n').filter((l) => /Exception|Error|orivon windows|\tat /.test(l) && !/page has closed/.test(l))
      if (wrong.length) throw new Error('Java wrote an error')
      console.log(`  ok   ${area}/${name} (${Math.round((Date.now() - began) / 1000)} s; ${desk.compared.join(', ')})`)
      return true
    } catch (error) {
      console.log(`  FAIL ${area}/${name}: ${error.message}\n${java.errors().split('\n').slice(0, 25).map((l) => `     ! ${l}`).join('\n')}\n     output: ${JSON.stringify(java.output().slice(-600))}`)
      return false
    }
  }
}

let passed = 0, failed = 0, skipped = 0
for (const each of wanted) {
  const [area, only] = each.split('/')
  const names = readdirSync(join(TESTS, area, 'programs')).filter((f) => f.endsWith('.steps.mjs')).map((f) => basename(f, '.steps.mjs')).filter((n) => !only || n === only)
  if (names.length === 0) { console.log(`${each}: no program`); failed++; continue }
  const out = mkdtempSync(join(tmpdir(), 'java-windows-app-'))
  compile(area, [], out)
  for (const name of names) {
    const ok = await one(area, name, join(out, 'app.jar'))
    if (ok === undefined) skipped++
    else if (ok) passed++
    else failed++
  }
  rmSync(out, { recursive: true, force: true })
}
console.log(`total: ${passed} ok, ${failed} failed${skipped ? `, ${skipped} not run` : ''}`)
process.exit(failed === 0 ? 0 : 1)
