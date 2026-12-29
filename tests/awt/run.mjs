// SPDX-License-Identifier: MIT
// AWT's own components, and what JavaFX has of its own in the port (Fx*), used by mouse and keyboard: each program of programs/ prints what it is told and what it sees, and
// <Name>.expected holds what desktop Java of the same release printed on X11.
//
//   node --experimental-wasm-exnref tests/awt/run.mjs [--tab | --node | --record] [--keep] [<Name>...]
//
//   --tab      (the default) in a tab of Orivon ($ORIVON, tests/tab/README.md), by the browser's own mouse and keyboard
//   --node     on the WASIX host in Node, by a user that sends what a page would; FxPlaces and Mice are about the page, and only run in a tab
//   --record   desktop Java under Xvfb, by java.awt.Robot, three times: <Name>.expected is written where all three agree
//   TAB_PICTURES=<folder>   keeps a picture of the tab at the end of each program
//
//   JAVA_WASM, JAVA_HOME_IMAGE (its fonts, for --record), SHIM, DESKTOP_JAVA   as for tests/run.sh. VM: more options for Java.
//
// A program of the tab or of Node writes "DO <what>" (programs/Hands.java); it is done here, and a line on its input says so.
import { execFileSync, spawn, spawnSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { cpSync, existsSync, linkSync, copyFileSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync, chmodSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const HERE = dirname(fileURLToPath(import.meta.url))
const HOME = '/usr/lib/jvm/orivon'
const flags = new Set(process.argv.slice(2).filter((a) => a.startsWith('-')))
const named = process.argv.slice(2).filter((a) => !a.startsWith('-'))
const { DESKTOP_JAVA, JAVA_WASM, JAVA_HOME_IMAGE, ORIVON } = process.env
const mode = flags.has('--record') ? 'record' : flags.has('--node') ? 'node' : 'tab'
for (const name of mode === 'record' ? ['DESKTOP_JAVA', 'JAVA_HOME_IMAGE'] : ['DESKTOP_JAVA', 'JAVA_WASM', 'JAVA_HOME_IMAGE', ...(mode === 'tab' ? ['ORIVON'] : ['SHIM'])]) if (!process.env[name]) { console.error(`${name} is not set`); process.exit(2) }
const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

// What the page's own part does (plugin/runtime/windows.js) is not there for a user that Node plays.
const PAGE_ONLY = mode === 'node' ? ['FxPlaces', 'Mice'] : []
const names = named.length ? named : readdirSync(join(HERE, 'programs')).filter((f) => f.endsWith('.java') && f !== 'Hands.java').map((f) => f.slice(0, -5)).filter((name) => !PAGE_ONLY.includes(name))
const { JAVA_TOOL_OPTIONS, _JAVA_OPTIONS, JDK_JAVA_OPTIONS, ...env } = process.env
const out = mkdtempSync(join(tmpdir(), 'java-awt-'))
chmodSync(out, 0o755)
// Desktop Java has no JavaFX: OpenJFX of the same release, which ours has in it.
const LIB = join(HERE, '../jars/lib')
const openjfx = readFileSync(join(HERE, '../jars/openjfx.sha256'), 'utf8').trim().split('\n').map((line) => join(LIB, line.split('/').at(-1)))
const isFx = (name) => name.startsWith('Fx')
if (openjfx.some((jar) => !existsSync(jar))) execFileSync('sh', [join(HERE, '../jars/fetch.sh'), 'openjfx.sha256'], { stdio: 'inherit' })
const DRAWN = ['-Dprism.order=sw', '-Dprism.lcdtext=false']
const EXPORTS = ['sun.awt', 'java.awt.peer'].flatMap((name) => ['--add-exports', `java.desktop/${name}=ALL-UNNAMED`])
execFileSync(join(DESKTOP_JAVA, 'bin/javac'), ['-nowarn', ...EXPORTS, '-cp', openjfx.join(':'), '-d', join(out, 'classes'), ...readdirSync(join(HERE, 'programs')).map((f) => join(HERE, 'programs', f))], { env, stdio: ['ignore', 'ignore', 'inherit'] })
execFileSync(join(DESKTOP_JAVA, 'bin/jar'), ['--create', '--file', join(out, 'awt.jar'), '-C', join(out, 'classes'), '.'], { env })
const opens = (...packages) => [...EXPORTS, ...packages.flatMap((name) => ['--add-opens', `java.desktop/${name}=ALL-UNNAMED`])]
const vm = (process.env.VM ?? '').split(' ').filter(Boolean)
const LIMIT = 240_000

/** What it printed, without what it asked for. */
const facts = (text, code) => text.split('\n').filter((line) => !line.startsWith('DO ')).join('\n') + (code === 0 ? '' : `[exit ${code}]\n`)

async function onDesktop (name) {
  // The fonts JavaFX finds are ours alone, so that it measures and draws with the same.
  const fonts = join(out, 'fonts.conf')
  writeFileSync(fonts, `<?xml version="1.0"?><!DOCTYPE fontconfig SYSTEM "fonts.dtd"><fontconfig><dir>${JAVA_HOME_IMAGE}/lib/fonts</dir><cachedir>${out}/fonts-cache</cachedir></fontconfig>`)
  const fx = isFx(name) ? [...DRAWN, '--enable-native-access=javafx.graphics', '--module-path', openjfx.join(':'), '--add-modules', 'javafx.controls,javafx.fxml,javafx.swing'] : []
  // xvfb-run puts both outputs of a program into one.
  const child = spawn('xvfb-run', ['-a', '-s', '-screen 0 1000x700x24', 'sh', '-c', 'exec "$0" "$@" 2> /dev/null', join(DESKTOP_JAVA, 'bin/java'), ...opens('sun.awt', 'sun.awt.X11'), ...fx, '-cp', join(out, 'awt.jar'), name], { env: isFx(name) ? { ...env, FONTCONFIG_FILE: fonts } : env, stdio: ['ignore', 'pipe', 'inherit'] })
  let text = ''
  child.stdout.on('data', (part) => { text += part })
  const late = setTimeout(() => child.kill(), LIMIT)
  const code = await new Promise((resolve) => child.on('close', resolve))
  clearTimeout(late)
  return facts(text, code)
}

/** Does what the program asks, one thing after another; `hands` has a function for each. */
function helper (hands, answer) {
  let text = '', last = Promise.resolve()
  return (part) => {
    text += part
    for (let end; (end = text.indexOf('\n')) >= 0; text = text.slice(end + 1)) {
      const line = text.slice(0, end)
      if (!line.startsWith('DO ')) continue
      const [what, ...rest] = line.slice(3).split(' ')
      last = last.then(async () => { answer(`${await hands[what](...rest) ?? ''}\n`) }).catch((error) => { console.error(`${line}: ${error.message}`) })
    }
  }
}

const options = (cp) => ['-XX:+UseSerialGC', '-Xmx512m', '-Xss1m', '-XX:-UsePerfData', ...vm, ...opens('sun.awt', 'sun.awt.wasm', 'sun.lwawt'), '-Dhands=true', ...DRAWN, '-cp', cp]
const environment = { ORIVON_JVM_WINDOWS: '1', JAVA_HOME: HOME, HOME: '/home', TMPDIR: '/tmp', PWD: '/work', LANG: 'C.UTF-8', TZ: 'UTC', PATH: `${HOME}/bin:/usr/bin:/bin` }

async function nodeSide () {
  const { runOnHost } = await import('../../plugin/tests/windows/host.mjs')
  const { NodeDesk } = await import('../windows/desk.mjs')
  const { NodeHands } = await import('./node-hands.mjs')
  return {
    async run (name) {
      const root = mkdtempSync(join(tmpdir(), 'java-awt-root-'))
      for (const folder of ['app', 'work', 'tmp', 'home', `.${HOME}/bin`]) mkdirSync(join(root, folder), { recursive: true })
      cpSync(JAVA_HOME_IMAGE, join(root, HOME), { recursive: true })
      try { linkSync(JAVA_WASM, join(root, HOME, 'bin/java')) } catch { copyFileSync(JAVA_WASM, join(root, HOME, 'bin/java')) }
      copyFileSync(join(out, 'awt.jar'), join(root, 'app/awt.jar'))
      const waiting = [], watchers = new Set()
      const stdin = { get available () { return waiting.length }, ended: false, take: (n) => new Uint8Array(waiting.splice(0, n)), onChange (f) { watchers.add(f); return () => watchers.delete(f) } }
      let take = () => {}, held = ''
      const java = await runOnHost(JAVA_WASM, [], Object.entries(environment).map(([k, v]) => `${k}=${v}`), {
        dir: root, cwd: '/work', path: `${HOME}/bin/java`, pid: 2, stdin, onOutput: (part) => { held += part; take() }, args: [`${HOME}/bin/java`, ...options('/app/awt.jar'), name]
      })
      const hands = new NodeHands(new NodeDesk(java.stream))
      const help = helper(hands, (line) => { waiting.push(...Buffer.from(line)); for (const f of [...watchers]) f() })
      take = () => { const part = held; held = ''; help(part) }
      take()
      const end = await Promise.race([java.ended, pause(LIMIT).then(() => ({ code: 'timeout' }))])
      const said = { out: facts(java.output(), end.code), err: java.errors() }
      java.close()
      await Promise.race([java.ended.catch(() => {}), pause(5000)])
      if (!flags.has('--keep')) rmSync(root, { recursive: true, force: true })
      return said
    },
    async end () {}
  }
}

async function tabSide () {
  const { openBrowser, javaFiles } = await import('../tab/orivon.mjs')
  const { TabHands } = await import('./tab-hands.mjs')
  const spool = join(out, 'spool')
  mkdirSync(spool)
  const jar = readFileSync(join(out, 'awt.jar')), sha256 = createHash('sha256').update(jar).digest('hex')
  copyFileSync(join(out, 'awt.jar'), join(spool, sha256))
  const browser = await openBrowser(ORIVON, spool, () => {})
  // Room for the screen of the programs, whatever the browser puts around a page.
  await browser.app.evaluate(({ BrowserWindow }) => { for (const window of BrowserWindow.getAllWindows()) { window.unmaximize(); window.setSize(1400, 1000) } })
  const site = await javaFiles({ wasm: JAVA_WASM, image: JAVA_HOME_IMAGE }, spool, browser.mostBytes)
  let count = 0
  return {
    async run (name) {
      const said = { out: '', err: '' }, page = []
      const origin = `https://awt-${++count}-${site.key}.orivon.test`
      await browser.install(origin, site)
      let help = () => {}, gone
      const lost = new Promise((resolve) => { gone = (why) => resolve({ code: why }) })
      const decoders = [undefined, new TextDecoder(), new TextDecoder()]
      const tab = await browser.open(origin, {
        console: (message) => { if (['error', 'warning'].includes(message.type())) page.push(message.text()) },
        error: (error) => { page.push(String(error)) },
        gone,
        said (message) {
          if (!message.out) return
          const text = decoders[message.out].decode(Buffer.from(message.data, 'base64'), { stream: true })
          if (message.out === 1) { said.out += text; help(text) } else said.err += text
        }
      })
      try {
        help = helper(new TabHands(tab.page), (line) => { void tab.page.evaluate((data) => globalThis.tabJava.input('awt', data), Buffer.from(line).toString('base64')) })
        await tab.page.setInputFiles('#files', [join(spool, sha256)])
        await tab.page.evaluate((hashes) => globalThis.tabJava.take(hashes), [sha256])
        const entries = [{ type: 'file', path: '/app/awt.jar', site: true, sha256 }, ...['/work', '/tmp', '/home'].map((path) => ({ type: 'dir', path }))]
        const ran = tab.page.evaluate((given) => globalThis.tabJava.run(given), { id: 'awt', java: site.java, entries, args: [...options('/app/awt.jar'), name], cwd: '/work', env: environment })
        const end = await Promise.race([ran, lost, pause(LIMIT).then(() => ({ code: 'timeout' }))])
        if (process.env.TAB_PICTURES) await tab.page.screenshot({ path: join(process.env.TAB_PICTURES, `${name}.png`) }).catch(() => {})
        return { out: facts(said.out, end.error ?? end.code ?? end.signal), err: said.err, page }
      } finally { await browser.close(tab) }
    },
    end: () => browser.end()
  }
}

/** Electron refuses to run as root: the whole of this runs again as another user, on a display of its own. */
if (mode === 'tab' && process.env.AWT_INSIDE === undefined) {
  rmSync(out, { recursive: true, force: true })
  const kept = Object.fromEntries(Object.entries(process.env).filter(([name]) => /^(DESKTOP_JAVA|JAVA_WASM|JAVA_HOME_IMAGE|ORIVON|PATH|VM|TAB_PICTURES|SHIM)$/.test(name)))
  const inside = { LANG: 'C.UTF-8', CI: 'true', ORIVON_WINDOW_NO_FOCUS: '1', AWT_INSIDE: '1', ...kept }
  const words = [process.execPath, join(ORIVON, 'scripts/run/run-headless.mjs'), process.execPath, fileURLToPath(import.meta.url), ...process.argv.slice(2)]
  const user = process.env.TAB_USER ?? 'orv'
  const child = process.getuid?.() === 0
    ? spawn('runuser', ['-u', user, '--', 'env', '-i', `HOME=/home/${user}`, `USER=${user}`, ...Object.entries(inside).map(([k, v]) => `${k}=${v}`), ...words], { stdio: 'inherit', cwd: ORIVON })
    : spawn(words[0], words.slice(1), { stdio: 'inherit', cwd: ORIVON, env: { ...process.env, ...inside } })
  child.on('exit', (code) => process.exit(code ?? 1))
} else await all()

async function all () {
  let bad = 0
  const side = mode === 'record' ? undefined : mode === 'node' ? await nodeSide() : await tabSide()
  const recorded = async (name) => {
    const file = join(HERE, `${name}.expected`)
    const answers = []
    for (let i = 0; i < 3; i++) answers.push(await onDesktop(name))
    const same = answers.every((answer) => answer === answers[0]) && answers[0] !== ''
    if (same) writeFileSync(file, answers[0]); else bad++
    console.log(same ? `  written ${name}: ${answers[0].split("\n").length - 1} lines` : `  FAIL ${name}: desktop Java does not give one answer`)
    if (!same) answers.forEach((answer, i) => writeFileSync(join(tmpdir(), `awt-${name}-${i + 1}.txt`), answer))
  }
  if (mode === 'record') await Promise.all(names.map(recorded))
  else for (const name of names) {
    const file = join(HERE, `${name}.expected`)
    const began = Date.now()
    const { out: said, err, page = [] } = await side.run(name).catch((error) => ({ out: '', err: error.stack }))
    const wanted = existsSync(file) ? readFileSync(file, 'utf8') : ''
    if (said === wanted) { console.log(`  ok   ${name} (${Math.round((Date.now() - began) / 1000)} s)`); continue }
    bad++
    const kept = join(out, `${name}.said`)
    writeFileSync(kept, said)
    const { stdout } = spawnSync('diff', [file, kept], { encoding: 'utf8' })
    console.log(`  FAIL ${name}\n${stdout.split('\n').slice(0, 60).join('\n')}\n${err.split('\n').slice(0, 30).map((line) => `     ! ${line}`).join('\n')}\n${page.slice(0, 10).map((line) => `     page: ${line}`).join('\n')}`)
  }
  await side?.end()
  if (!flags.has('--keep')) rmSync(out, { recursive: true, force: true })
  console.log(`total: ${names.length - bad} ok, ${bad} failed`)
  process.exit(bad === 0 ? 0 : 1)
}
