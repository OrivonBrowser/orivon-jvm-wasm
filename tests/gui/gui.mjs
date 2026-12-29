// gui.mjs <script>.mjs [args]: runs a script of this folder, which does the same to one program on desktop Java, on a bare X server, and in a tab
// of Orivon, and prints where they differ. Needs JAVA_WASM, JAVA_HOME_IMAGE, DESKTOP_JAVA, ORIVON (built for its end-to-end runs),
// Xvfb and javac of DESKTOP_JAVA.
//   GUI_OUT    where pictures go (/tmp/orivon-gui)
//   GUI_JARS   more jars, by a comma: a program given `x.jar` as an argument finds it
//   TAB_SANDBOX=1   as every visitor has it (tests/tab/README.md)
import { execFileSync, spawn } from 'node:child_process'
import { createHash } from 'node:crypto'
import * as fs from 'node:fs'
import { basename, dirname, join, resolve } from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'

const HERE = dirname(fileURLToPath(import.meta.url)), HOME = '/usr/lib/jvm/orivon', LIB = join(HERE, '../jars/lib')
const { DESKTOP_JAVA, JAVA_WASM, JAVA_HOME_IMAGE, ORIVON } = process.env
export const OUT = process.env.GUI_OUT ?? '/tmp/orivon-gui'
const openjfx = fs.readFileSync(join(HERE, '../jars/openjfx.sha256'), 'utf8').trim().split('\n').map((line) => join(LIB, line.split('/').at(-1)))
/** What desktop Java needs to have JavaFX; ours has it. */
export const FX = ['-Dprism.order=sw', '-Dprism.lcdtext=false', '--enable-native-access=javafx.graphics', '--module-path', openjfx.join(':'), '--add-modules', 'javafx.controls,javafx.fxml,javafx.swing']
const jars = { 'gui.jar': join(OUT, 'gui.jar'), ...Object.fromEntries((process.env.GUI_JARS ?? '').split(',').filter(Boolean).map((jar) => [basename(jar), resolve(jar)])) }
export const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const TERMINAL = /^(OK|STATE|IMG|AT|WIN|ERR|READY)\b/

function buildJar () {
  const classes = join(OUT, 'classes')
  fs.rmSync(classes, { recursive: true, force: true })
  for (const folder of ['out', 'desk', 'classes', 'spool']) fs.mkdirSync(join(OUT, folder), { recursive: true })
  if (openjfx.some((jar) => !fs.existsSync(jar))) execFileSync('sh', [join(HERE, '../jars/fetch.sh'), 'openjfx.sha256'], { stdio: 'inherit' })
  const sources = [HERE, join(HERE, 'faults')].flatMap((folder) => fs.readdirSync(folder).filter((f) => f.endsWith('.java')).map((f) => join(folder, f)))
  const others = Object.values(jars).slice(1)
  // An editor's own classes are there only when its jar is.
  const wanted = sources.filter((f) => !f.endsWith('Rsta.java') || others.some((jar) => jar.includes('rsyntaxtextarea')))
  execFileSync(join(DESKTOP_JAVA, 'bin/javac'), ['-nowarn', '-cp', [...openjfx, ...others].join(':'), '-d', classes, ...wanted], { env: plain(), stdio: ['ignore', 'ignore', 'inherit'] })
  execFileSync(join(DESKTOP_JAVA, 'bin/jar'), ['--create', '--file', jars['gui.jar'], '-C', classes, '.'], { env: plain() })
  fs.writeFileSync(join(OUT, 'fonts.conf'), `<?xml version="1.0"?><!DOCTYPE fontconfig SYSTEM "fonts.dtd"><fontconfig><dir>${JAVA_HOME_IMAGE}/lib/fonts</dir><cachedir>${OUT}/fonts-cache</cachedir>${[['serif', 'DejaVu Serif'], ['sans-serif', 'DejaVu Sans'], ['monospace', 'DejaVu Sans Mono']].map(([name, font]) => `<alias><family>${name}</family><prefer><family>${font}</family></prefer></alias>`).join('')}</fontconfig>`)
}
function plain () { const { JAVA_TOOL_OPTIONS, _JAVA_OPTIONS, JDK_JAVA_OPTIONS, ...env } = process.env; return env }

/** An X server with no window manager, for desktop Java. */
let server
export function display () {
  server ??= new Promise((resolve, reject) => {
    const p = spawn('Xvfb', ['-displayfd', '3', '-screen', '0', '1600x1000x24', '-nolisten', 'tcp'], { stdio: ['ignore', 'ignore', 'ignore', 'pipe'] })
    p.on('error', reject)
    p.stdio[3].once('data', (d) => { resolve({ name: `:${String(d).trim()}`, end: () => p.kill() }) })
  })
  return server
}

class Side {
  buffer = ''; cells = []
  async line (seconds = 60) {
    const end = Date.now() + seconds * 1000
    for (;;) {
      let i
      while ((i = this.buffer.indexOf('\n')) >= 0) {
        const l = this.buffer.slice(0, i); this.buffer = this.buffer.slice(i + 1)
        if (l.startsWith('CELL ')) { const [, name, ...rest] = l.split(' '); this.cells.push([name, rest.join(' ')]) } else if (TERMINAL.test(l)) return l; else this.other = (this.other ?? '') + l + '\n'
      }
      if (this.dead) throw new Error(`java ended: ${await this.errors()}`)
      if (Date.now() > end) throw new Error(`no answer within ${seconds} s: ${await this.errors()}`)
      await this.pump()
    }
  }
  async cmd (text, seconds) { await this.send(text); return this.line(seconds) }
}

export class Desktop extends Side {
  static async start (main, vm = [], { args = [], cwd = join(OUT, 'desk') } = {}) {
    const s = new Desktop()
    s.err = ''
    s.p = spawn(join(DESKTOP_JAVA, 'bin/java'), ['-Dawt.useSystemAAFontSettings=on', '-Duser.language=en', '-Duser.country=US', ...vm, '-cp', Object.values(jars).join(':'), main, ...args.map((arg) => jars[arg] ?? arg)],
      { env: { ...plain(), FONTCONFIG_FILE: join(OUT, 'fonts.conf'), DISPLAY: (await display()).name, LANG: 'C.UTF-8', TZ: 'UTC' }, cwd })
    s.p.stdout.on('data', (d) => { s.buffer += d }); s.p.stderr.on('data', (d) => { s.err += d }); s.p.on('exit', (c) => { s.dead = true; s.code = c })
    return s
  }
  send (t) { this.p.stdin.write(t + '\n') }
  pump () { return sleep(10) }
  errors () { return this.err.slice(-2000) }
  close () { this.p.kill('SIGKILL') }
}

let browser, site, count = 0, current
/** The tab of the last program: what rpc's words mean by `c`. */
const c = { get app () { return browser.app }, get view () { return current.tab.page }, get url () { return current.tab.url }, state: {}, fs }
const AsyncFunction = (async () => {}).constructor
export const rpc = async (body) => await new AsyncFunction('c', body)(c) ?? null

export class Tab extends Side {
  static async start (main, vm = [], { args = [] } = {}) {
    if (browser === undefined) {
      const { openBrowser, javaFiles } = await import('../tab/orivon.mjs')
      browser = await openBrowser(ORIVON, join(OUT, 'spool'), () => {})
      await browser.app.evaluate(({ BrowserWindow }) => { for (const window of BrowserWindow.getAllWindows()) { window.unmaximize(); window.setSize(1400, 1000) } })
      site = await javaFiles({ wasm: JAVA_WASM, image: JAVA_HOME_IMAGE }, join(OUT, 'spool'), browser.mostBytes)
    }
    const s = new Tab()
    Object.assign(s, { err: '', page: [], id: `g${++count}` })
    c.state = {}
    const origin = `https://gui-${count}-${site.key}.orivon.test`
    await browser.install(origin, site)
    const decoders = [undefined, new TextDecoder(), new TextDecoder()]
    s.tab = await browser.open(origin, {
      console: (message) => { if (['error', 'warning'].includes(message.type())) s.page.push(message.text()) },
      error: (error) => { s.page.push(String(error)) },
      gone: (why) => { if (!s.closing) { s.dead = true; s.error = why } },
      said (message) {
        if (!message.out) return
        const text = decoders[message.out].decode(Buffer.from(message.data, 'base64'), { stream: true })
        if (message.out === 1) s.buffer += text; else s.err += text
      }
    })
    current = s
    const files = Object.entries(jars).map(([name, path]) => ({ name, path, sha256: createHash('sha256').update(fs.readFileSync(path)).digest('hex') }))
    await s.tab.page.setInputFiles('#files', files.map((file) => file.path))
    await s.tab.page.evaluate((hashes) => globalThis.tabJava.take(hashes), files.map((file) => file.sha256))
    const entries = [...files.map((file) => ({ type: 'file', path: `/app/${file.name}`, site: true, sha256: file.sha256 })), ...['/work', '/tmp', '/home'].map((path) => ({ type: 'dir', path }))]
    const env = { ORIVON_JVM_WINDOWS: '1', JAVA_HOME: HOME, HOME: '/home', TMPDIR: '/tmp', PWD: '/work', LANG: 'C.UTF-8', TZ: 'UTC', PATH: `${HOME}/bin:/usr/bin:/bin`, ...(process.env.GUI_SCALE ? { TAB_SCALE: process.env.GUI_SCALE } : {}) }
    const words = ['-Xmx512m', '-Xss1m', '-XX:-UsePerfData', '-Dawt.useSystemAAFontSettings=on', '-Duser.language=en', '-Duser.country=US', ...vm, '-cp', files.map((file) => `/app/${file.name}`).join(':'), main, ...args.map((arg) => (jars[arg] ? `/app/${arg}` : arg))]
    void s.tab.page.evaluate((given) => globalThis.tabJava.run(given), { id: s.id, java: site.java, entries, args: words, cwd: '/work', env })
      .then((end) => { Object.assign(s, { dead: true, code: end.code ?? end.signal, error: end.error }) }, (error) => { if (!s.closing) Object.assign(s, { dead: true, error: error.message }) })
    return s
  }
  async send (t) { await this.tab.page.evaluate(([id, data]) => globalThis.tabJava.input(id, data), [this.id, Buffer.from(`${t}\n`).toString('base64')]) }
  pump () { return sleep(10) }
  state () { return { err: this.err, closed: this.dead === true, code: this.code } }
  errors () { return `${this.error ?? ''} ${this.err.slice(-2000)} ${this.page.join('\n').slice(0, 1000)}` }
  async close () { this.closing = true; await browser.close(this.tab) }
}

/** Electron refuses to run as root: the script runs as another user, on a display of its own. */
if (process.argv[1] === fileURLToPath(import.meta.url)) {
  for (const name of ['DESKTOP_JAVA', 'JAVA_WASM', 'JAVA_HOME_IMAGE', 'ORIVON']) if (!process.env[name]) { console.error(`${name} is not set`); process.exit(2) }
  const [script, ...rest] = process.argv.slice(2)
  buildJar()
  const user = process.env.TAB_USER ?? 'orv', root = process.getuid?.() === 0
  if (root) execFileSync('chown', ['-R', user, OUT])
  const kept = Object.entries(process.env).filter(([name]) => /^(DESKTOP_JAVA|JAVA_WASM|JAVA_HOME_IMAGE|ORIVON|PATH|SHIM|GUI_\w+|TAB_\w+|KEEP|PAGE|ONLY|T|Z)$/.test(name))
  const env = Object.fromEntries([['LANG', 'C.UTF-8'], ['CI', 'true'], ['ORIVON_WINDOW_NO_FOCUS', '1'], ...kept])
  const words = [process.execPath, join(ORIVON, 'scripts/run/run-headless.mjs'), process.execPath, '--input-type=module', '-e',
    `const g = await import(${JSON.stringify(pathToFileURL(join(HERE, 'gui.mjs')).href)}); process.argv.splice(1, 0, 'gui'); try { await import(${JSON.stringify(pathToFileURL(resolve(HERE, script)).href)}) } catch (error) { console.log('ERR', error.stack); process.exitCode = 1 } await g.finish()`, '--', ...rest]
  const child = root
    ? spawn('runuser', ['-u', user, '--', 'env', '-i', `HOME=/home/${user}`, `USER=${user}`, ...Object.entries(env).map(([k, v]) => `${k}=${v}`), ...words], { stdio: 'inherit', cwd: ORIVON })
    : spawn(words[0], words.slice(1), { stdio: 'inherit', cwd: ORIVON, env: { ...process.env, ...env } })
  child.on('exit', (code) => process.exit(code ?? 1))
}
export async function finish () {
  await browser?.end()
  if (server) (await server).end()
  process.exit()
}
