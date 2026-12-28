// `orivon-sdk build` and `check` on the three sample projects, with the stand-in for Java: what each ships and asks for.
import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { copyFileSync, existsSync, readFileSync, readdirSync, rmSync, symlinkSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { test } from 'node:test'
import { gunzipSync } from 'node:zlib'
import { appJar, build, project, sdk, temporary } from './support.mjs'
import { makeDist } from './stand-in/make-dist.mjs'
import { classHead } from './make-jar.mjs'

const json = (file) => JSON.parse(readFileSync(file, 'utf8'))
const PLUGINS = 'orivon-plugins/orivon-jvm-wasm'
const sha = (file, gzip) => createHash('sha256').update(gzip === true ? gunzipSync(readFileSync(file)) : readFileSync(file)).digest('hex')

/** A stand-in that holds a second program, as a package with one that loads libraries does. */
function withPic (dist) {
  copyFileSync(join(dist, 'java.wasm'), join(dist, 'java-pic.wasm'))
  const listed = json(join(dist, 'jdk.json'))
  writeFileSync(join(dist, 'jdk.json'), JSON.stringify({ ...listed, pic: { url: 'java-pic.wasm', sha256: listed.program.sha256 } }))
  return dist
}

function shipped (root) {
  const dir = join(root, 'dist', PLUGINS)
  const site = json(join(dir, 'site.json'))
  for (const one of [site.program, ...site.files, ...site.jars, ...(site.read ?? []), ...(site.writable ?? [])]) assert.equal(sha(join(root, 'dist', decodeURIComponent(one.url.slice(1))), one.gzip), one.sha256, one.url)
  return { dir, site, manifest: json(join(root, 'dist/.well-known/orivon.json')) }
}

test('a jar and settings, no code: the plugin brings the page', () => {
  const root = project({}, { 'orivon-jvm': { jar: 'app.jar', show: 'console' } })
  appJar(root)
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  const { site, manifest } = shipped(root)
  assert.equal(site.jar, 'app.jar')
  assert.equal(site.show, 'console')
  assert.deepEqual(manifest.capabilities, { fs: {} })
  assert.equal(manifest.crossOriginIsolated, true)
  assert.ok(existsSync(join(root, 'dist/index.html')))
  assert.ok(readdirSync(join(root, 'dist')).some((name) => /^page\..*\.js$/.test(name)), readdirSync(join(root, 'dist')).join(' '))
  const checked = sdk(root, ['check'])
  assert.equal(checked.code, 0, checked.text)
})

test('a page the program serves: the listener and the frame, and only the network written', () => {
  const root = project({}, { 'orivon-jvm': { jar: 'app.jar', show: 'http://localhost:7657/', net: { tcp: { connect: ['*:443'] } } } })
  appJar(root)
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  const { manifest } = shipped(root)
  assert.deepEqual(manifest.capabilities.net, { tcp: { connect: ['*:443'], listen: { local: ['7657'] } } })
  assert.deepEqual(manifest.capabilities.web, { embed: { origins: ['http://*.localhost:7657'] } })
})

test('files the program reads are shipped beside its jar, a jar among them once', () => {
  const root = project({ 'data/deep/map.txt': 'a map', 'data/odd name.war': 'war', 'data/.hidden': 'no', 'data.config': 'x=1' }, { 'orivon-jvm': { jar: 'data/app.jar', files: ['data', 'data.config'] } })
  appJar(root, 'data/app.jar')
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  const { site } = shipped(root)
  assert.deepEqual(site.jars.map((jar) => jar.path), ['data/app.jar'])
  assert.deepEqual(site.read.map((one) => one.path).sort(), ['data.config', 'data/deep/map.txt', 'data/odd name.war'])
  const missing = project({}, { 'orivon-jvm': { jar: 'app.jar', files: ['none'] } })
  appJar(missing)
  assert.match(build(missing).text, /"orivon-jvm"\.files names none, which is not there/)
})

test('a link that leads out of the project ships nothing, wherever on the way to a file it stands', () => {
  const elsewhere = temporary()
  writeFileSync(join(elsewhere, 'id_rsa'), 'a secret')
  appJar(elsewhere, 'other.jar')
  const linked = { data: { files: ['data'] }, 'deep/in': { files: ['deep/in/id_rsa'] }, jars: { jars: ['jars'] }, 'one.jar': { jars: ['one.jar'] } }
  for (const [link, settings] of Object.entries(linked)) {
    const root = project({ 'deep/file': 'x' }, { 'orivon-jvm': { jar: 'app.jar', ...settings } })
    appJar(root)
    symlinkSync(link === 'one.jar' ? join(elsewhere, 'other.jar') : elsewhere, join(root, link))
    const made = build(root)
    assert.notEqual(made.code, 0, link)
    assert.match(made.text, /outside the project, or a link leads out of it/, link)
  }
  // A link to another folder of the project is a way to a file of it.
  const root = project({ 'real/a.txt': 'a' }, { 'orivon-jvm': { jar: 'app.jar', files: ['data'] } })
  appJar(root)
  symlinkSync('real', join(root, 'data'))
  assert.equal(build(root).code, 0)
  assert.deepEqual(shipped(root).site.read.map((one) => one.path), ['data/a.txt'])
})

test('code that starts java: jars named in code and on a Class-Path are shipped', () => {
  const root = project({
    'orivon.json': '{ "id": "org.example.code", "name": "Code", "framework": "html" }',
    'index.html': '<!doctype html><title>Code</title><script type="module" src="main.js"></script>\n',
    'main.js': "import { spawn } from 'child_process'\nimport { java } from 'orivon-jvm-wasm'\nspawn('java', ['-jar', 'lib/tool.jar'])\njava(['-jar', 'app.jar'])\n"
  })
  appJar(root, 'lib/tool.jar', { 'META-INF/MANIFEST.MF': 'Manifest-Version: 1.0\nClass-Path: dep%20one.jar\n', 'T.class': classHead(71) })
  appJar(root, 'lib/dep one.jar')
  appJar(root)
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  const { site } = shipped(root)
  assert.deepEqual(site.jars.map((jar) => jar.path).sort(), ['app.jar', 'lib/dep one.jar', 'lib/tool.jar'])
  const bundle = readdirSync(join(root, 'dist')).find((name) => /^main\..*\.js$/.test(name))
  const text = readFileSync(join(root, 'dist', bundle), 'utf8')
  assert.match(text, /orivon-jvm-wasm\/java\.wasm/)
  assert.match(text, /UseSerialGC/)
})

test('a jar that cannot work is a problem that names what', () => {
  const root = project({}, { 'orivon-jvm': { jar: 'app.jar' } })
  appJar(root, 'app.jar', { 'New.class': classHead(72), 'natives/libx.so': 'x' })
  const made = build(root)
  assert.equal(made.code, 1, made.text)
  assert.match(made.text, /New\.class was compiled for Java 28/)
  assert.match(made.text, /natives\/libx\.so/)
  assert.equal(existsSync(join(root, 'dist')), false)
})

test('native libraries the program does without are a warning', () => {
  const root = project({}, { 'orivon-jvm': { jar: 'app.jar', nativeLibraries: 'optional' } })
  appJar(root, 'app.jar', { 'natives/libx.so': 'x' })
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  assert.match(made.text, /natives\/libx\.so/)
})

test('a folder of Java that does not hold what it lists stops the build', () => {
  const root = project({}, { 'orivon-jvm': { jar: 'app.jar' } })
  appJar(root)
  const made = build(root, { ORIVON_JVM_DIST: root })
  assert.equal(made.code, 1, made.text)
  assert.match(made.text, /jdk\.json/)
})

test('every site carries the licences and the source, and check fails without them', () => {
  const root = project({}, { 'orivon-jvm': { jar: 'app.jar' } })
  appJar(root)
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  const { dir } = shipped(root)
  for (const name of ['THIRD-PARTY-NOTICES', 'SOURCE.txt', 'LICENSE.orivon-jvm-wasm.txt']) assert.ok(readFileSync(join(dir, name)).length > 0, name)
  assert.match(readFileSync(join(dir, 'LICENSE.orivon-jvm-wasm.txt'), 'utf8'), /MIT License/)
  for (const missing of ['SOURCE.txt', 'THIRD-PARTY-NOTICES']) {
    const dist = makeDist(temporary())
    rmSync(join(dist, missing))
    const checked = sdk(root, ['check'], { ORIVON_JVM_DIST: dist })
    assert.equal(checked.code, 1, checked.text)
    assert.match(checked.text, new RegExp(`${missing}: it is not there`))
    assert.equal(build(root, { ORIVON_JVM_DIST: dist }).code, 1)
  }
})

test('files the program reads are shipped beside its jar, a jar among them once, and writable ones apart', () => {
  const root = project({ 'data/deep/map.txt': 'a map', 'data/odd name.war': 'war', 'data/.hidden': 'no', 'data.config': 'x=1', 'state/db': 'd' }, { 'orivon-jvm': { jar: 'data/app.jar', files: ['data', 'data.config', { path: 'state', writable: true }] } })
  appJar(root, 'data/app.jar')
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  const { site } = shipped(root)
  assert.deepEqual(site.jars.map((jar) => jar.path), ['data/app.jar'])
  assert.deepEqual(site.read.map((one) => one.path).sort(), ['data.config', 'data/deep/map.txt', 'data/odd name.war'])
  assert.deepEqual(site.writable.map((one) => one.path), ['state/db'])
  const wrong = project({}, { 'orivon-jvm': { jar: 'app.jar', files: ['none'] } })
  appJar(wrong)
  assert.match(build(wrong).text, /"orivon-jvm"\.files names none, which is not there/)
})

test('a jar with a Linux library is told what to build, and the site\'s own build of it takes the program that loads libraries', () => {
  const root = project({}, { 'orivon-jvm': { jar: 'app.jar' } })
  appJar(root, 'app.jar', { 'org/x/Linux/x86_64/libfoo.so': 'x' })
  const told = build(root)
  assert.equal(told.code, 1, told.text)
  assert.match(told.text, /Build libfoo\.so from its sources .*jni-lib\.sh/)
  const settings = { 'orivon-jvm': { jar: 'app.jar', nativeLibraries: ['native/libfoo.so'] } }
  const own = project({ 'native/libfoo.so': Buffer.from([0, 97, 115, 109, 1, 0, 0, 0]) }, settings)
  appJar(own, 'app.jar', { 'org/x/Linux/x86_64/libfoo.so': 'x' })
  const noPic = build(own)
  assert.equal(noPic.code, 1, noPic.text)
  assert.match(noPic.text, /this package of Java holds none/)
  const dist = withPic(makeDist(temporary()))
  const made = build(own, { ORIVON_JVM_DIST: dist })
  assert.equal(made.code, 0, made.text)
  const { site, dir } = shipped(own)
  assert.match(site.program.url, /java-pic\.wasm$/)
  assert.equal(existsSync(join(dir, 'java.wasm')), false)
  assert.ok(site.files.some((file) => file.path === '/usr/lib/libfoo.so'))
  const elf = project({ 'libbar.so': '\x7fELF' }, { 'orivon-jvm': { jar: 'app.jar', nativeLibraries: ['libbar.so'] } })
  appJar(elf)
  assert.match(build(elf).text, /a library of a computer/)
})
