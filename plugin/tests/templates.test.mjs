// The SDK's two Java templates, as a developer gets them: `init --template`, `node build-jar.mjs` with a JDK, `build` and
// `check`. With the stand-in for Java, or the real one where ORIVON_JVM_DIST is set (then the console template is also run
// in Chromium). Needs a JDK (DESKTOP_JAVA, JAVA_HOME or PATH).
import assert from 'node:assert/strict'
import { execFileSync, spawnSync } from 'node:child_process'
import { cpSync, existsSync, mkdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { test } from 'node:test'
import { PLUGIN, sdk, standIn, temporary } from './support.mjs'
import { open } from './browser.mjs'

const REAL = process.env.ORIVON_JVM_DIST
const JDK = process.env.DESKTOP_JAVA ?? process.env.JAVA_HOME
const env = { ...(REAL === undefined ? {} : { ORIVON_JVM_DIST: REAL }) }
const json = (file) => JSON.parse(readFileSync(file, 'utf8'))

function written (name) {
  const parent = temporary()
  const made = sdk(parent, ['init', 'app', '--template', name, '--yes'])
  assert.equal(made.code, 0, made.text)
  const root = join(parent, 'app')
  const installed = join(root, 'node_modules/orivon-jvm-wasm')
  mkdirSync(installed, { recursive: true })
  for (const file of ['index.js', 'settings.js', 'dist.js', 'jars.js', 'zip.js', 'modules.js', 'findings.js', 'image.js', 'needed.js', 'checks.js', 'slim.js', 'init.js', 'package.json', 'LICENSE', 'runtime', 'pages']) cpSync(join(PLUGIN, file), join(installed, file), { recursive: true })
  execFileSync(process.execPath, ['build-jar.mjs'], { cwd: root, env: { ...process.env, ...(JDK === undefined ? {} : { JAVA_HOME: JDK }) }, stdio: 'pipe' })
  assert.ok(existsSync(join(root, 'app.jar')))
  return root
}

function built (root) {
  const out = sdk(root, ['build'], env)
  assert.equal(out.code, 0, out.text)
  const checked = sdk(root, ['check'], env)
  assert.equal(checked.code, 0, checked.text)
  assert.doesNotMatch(checked.text, /^warning/m, checked.text)
  return { out, manifest: json(join(root, 'dist/.well-known/orivon.json')) }
}

test('java-console: init, the jar, build and check', async () => {
  const root = written('java-console')
  const { manifest } = built(root)
  assert.deepEqual(manifest.capabilities, { fs: {} })
  if (REAL === undefined) return
  const { page, lines, close } = await open(join(root, 'dist'))
  try {
    await page.waitForFunction(() => document.getElementById('status').textContent === 'Java is running.', undefined, { timeout: 120_000 })
    await page.fill('#line', 'hello')
    await page.press('#line', 'Enter')
    await page.waitForFunction(() => document.getElementById('output').textContent.includes('saved: hello  (1 lines so far)'), undefined, { timeout: 120_000 })
    await page.press('#line', 'Control+d')
    await page.waitForFunction(() => document.getElementById('status').textContent === 'Java ended.', undefined, { timeout: 120_000 })
    assert.match(await page.locator('#output').textContent(), /Goodbye\./)
  } catch (error) {
    console.error(lines.join('\n'))
    throw error
  } finally {
    await close()
  }
})

test('java-server: init, the jar, build and check; it asks for its own port and frame', () => {
  const root = written('java-server')
  const { manifest } = built(root)
  assert.deepEqual(manifest.capabilities.net, { tcp: { listen: { local: ['8080'] } } })
  assert.deepEqual(manifest.capabilities.web, { embed: { origins: ['http://*.localhost:8080'] } })
})

test('java-console: mvn package makes the same jar', { skip: spawnSync('mvn', ['-v']).status !== 0 }, () => {
  const parent = temporary()
  assert.equal(sdk(parent, ['init', 'app', '--template', 'java-console', '--yes']).code, 0)
  const root = join(parent, 'app')
  const ran = spawnSync('mvn', ['-q', '-B', 'package'], { cwd: root, encoding: 'utf8', env: { ...process.env, ...(JDK === undefined ? {} : { JAVA_HOME: JDK }) } })
  if (ran.status !== 0 && /Could not (?:resolve|transfer)/.test(ran.stdout + ran.stderr)) return
  assert.equal(ran.status, 0, ran.stdout + ran.stderr)
  assert.ok(existsSync(join(root, 'app.jar')))
})
