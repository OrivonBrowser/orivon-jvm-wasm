// What the plugin's tests share: a stand-in Java built once, sample projects with the plugin installed as a package is,
// and the SDK's command line run on them. ORIVON_SDK names a checkout of orivon-sdk, KIT the compiler's kit.
import { execFileSync, spawnSync } from 'node:child_process'
import { cpSync, mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { dirname, join } from 'node:path'
import { after } from 'node:test'
import { fileURLToPath } from 'node:url'
import { makeDist } from './stand-in/make-dist.mjs'
import { classHead, makeJar } from './make-jar.mjs'

export const PLUGIN = fileURLToPath(new URL('..', import.meta.url))
export const SDK = process.env.ORIVON_SDK ?? join(PLUGIN, '../../orivon-sdk')

const folders = []
after(() => { for (const folder of folders.splice(0)) rmSync(folder, { recursive: true, force: true }) })

export const temporary = () => { const dir = mkdtempSync(join(tmpdir(), 'orivon-jvm-test-')); folders.push(dir); return dir }

let dist
export const standIn = () => (dist ??= makeDist(temporary()))

export function writeFiles (root, files) {
  for (const [path, content] of Object.entries(files)) {
    mkdirSync(dirname(join(root, path)), { recursive: true })
    writeFileSync(join(root, path), content)
  }
}

/** A project of `files` with the plugin in its node_modules (copied, as npm installs a package). */
export function project (files, packageJson = {}) {
  const root = temporary()
  writeFiles(root, { 'package.json': JSON.stringify({ name: 'sample', version: '1.0.0', devDependencies: { 'orivon-jvm-wasm': '*' }, ...packageJson }), ...files })
  const installed = join(root, 'node_modules/orivon-jvm-wasm')
  mkdirSync(installed, { recursive: true })
  for (const name of ['index.js', 'settings.js', 'dist.js', 'jars.js', 'zip.js', 'modules.js', 'findings.js', 'image.js', 'needed.js', 'checks.js', 'slim.js', 'init.js', 'package.json', 'LICENSE', 'runtime', 'pages']) cpSync(join(PLUGIN, name), join(installed, name), { recursive: true })
  return root
}

export function appJar (root, path = 'app.jar', entries = {}) {
  mkdirSync(dirname(join(root, path)), { recursive: true })
  makeJar(join(root, path), { 'META-INF/MANIFEST.MF': 'Manifest-Version: 1.0\nMain-Class: Main\n', 'Main.class': classHead(61), ...entries })
}

/** `orivon-sdk <args>` in `root`: `{ code, text }`. */
export function sdk (root, args, env = {}) {
  const ran = spawnSync(process.execPath, [join(SDK, 'packages/sdk/bin/orivon-sdk.js'), ...args], { cwd: root, encoding: 'utf8', env: { ...process.env, ORIVON_JVM_DIST: standIn(), ...env }, timeout: 300_000 })
  return { code: ran.status, text: `${ran.stdout}${ran.stderr}` }
}

export const build = (root, env) => sdk(root, ['build'], env)
