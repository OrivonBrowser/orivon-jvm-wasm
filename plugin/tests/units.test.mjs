// The parts that need no site: the reading of a command line, and the start it makes.
import assert from 'node:assert/strict'
import { spawnSync } from 'node:child_process'
import { test } from 'node:test'
import { javaLine } from '../runtime/command-line.js'
import { classHead, makeJar } from './make-jar.mjs'
import { checkProgram } from '../checks.js'
import { modulesByName, packagesNamed } from '../needed.js'
import * as fs from 'node:fs'
import { readFileSync } from 'node:fs'
import { LAID_HOME, layHome } from '../runtime/home.js'
import { argumentsOf, filesOf, isJava, localeOf, missingCwd, startOf } from '../runtime/java.js'
import { classPathOf, findFiles, findJars, inspect, libraryName } from '../jars.js'
import { join } from 'node:path'
import { temporary, writeFiles } from './support.mjs'
import { frameAddress } from '../pages/web-address.js'
import { manifestOf, readSettings, webPage } from '../settings.js'

test('which commands are Java', () => {
  for (const command of ['java', 'javaw', '/usr/lib/jvm/orivon/bin/java', 'jre/bin/java']) assert.ok(isJava(command), command)
  for (const command of ['javac', '/usr/bin/java-thing', 'myjava', '/usr/bin/keytool']) assert.ok(!isJava(command), command)
})

test('a command line that starts Java', () => {
  const env = { JAVA_HOME: '/j', HOME: '/h' }
  assert.deepEqual(javaLine('java -jar app.jar "a b" \'$HOME\' "$HOME/x" c\\ d', env), { command: 'java', args: ['-jar', 'app.jar', 'a b', '$HOME', '/h/x', 'c d'], env: {}, merge: false })
  assert.deepEqual(javaLine('"${JAVA_HOME}/bin/java" -version 2>&1', env), { command: '/j/bin/java', args: ['-version'], env: {}, merge: true })
  assert.deepEqual(javaLine('cd server && X=1 java -jar s.jar', env), { command: 'java', args: ['-jar', 's.jar'], cwd: 'server', env: { X: '1' }, merge: false })
  for (const line of ['java -jar a.jar | cat', 'java -jar a.jar > log', 'java -jar a.jar; echo done', 'java -jar `ls`', 'java -jar a.jar &']) assert.ok(javaLine(line, env).refused, line)
  for (const line of ['echo before && java -jar a.jar', 'ls | java -jar a.jar', 'true; X=1 java -version', 'cd x && ls && java -version']) assert.ok(javaLine(line, env).refused, line)
  for (const line of ['echo java', 'echo x > java', 'ls | grep java', 'ls | grep jar', 'javac A.java', 'cd x && ls']) assert.equal(javaLine(line, env), undefined, line)
})

test('the arguments and files of a start', () => {
  assert.deepEqual(argumentsOf({}, ['-jar', 'a.jar']), ['-Xmx512m', '-Xss1m', '-XX:-UsePerfData', '-jar', 'a.jar'])
  assert.deepEqual(argumentsOf({}, ['-XX:MaxRAMPercentage=10']), ['-Xss1m', '-XX:-UsePerfData', '-XX:MaxRAMPercentage=10'])
  assert.deepEqual(argumentsOf({}, ['A'], { JAVA_TOOL_OPTIONS: '-Xmx1g -XX:+UseG1GC', JDK_JAVA_OPTIONS: '-Xss2m' }), ['-XX:-UsePerfData', 'A'])
  const file = (url) => ({ url, sha256: url })
  const data = { home: '/usr/lib/jvm/orivon', appPath: '/orivon/app', program: file('p'), files: [{ path: '/usr/lib/jvm/orivon/lib/modules', ...file('m') }], jars: [{ path: 'lib/a.jar', ...file('a') }] }
  assert.deepEqual(filesOf(data, '/orivon/app/sub', ['-cp', 'lib/a.jar:x', 'Main']).map((one) => one.path), [
    '/orivon/app/usr/lib/jvm/orivon/bin/java', '/orivon/app/usr/lib/jvm/orivon/lib/modules', '/orivon/app/lib/a.jar', '/orivon/app/sub/lib/a.jar'
  ])
})

test('the folder JAVA_HOME names is laid once for each Java, and a Java is told its own', { skip: process.platform === 'win32' && 'modes and /bin/sh' }, () => {
  const root = temporary()
  let written = 0
  const at = (path) => join(root, path)
  const files = {
    existsSync: (path) => fs.existsSync(at(path)),
    mkdirSync: (path, options) => fs.mkdirSync(at(path), options),
    writeFileSync: (path, text) => { written += 1; fs.writeFileSync(at(path), text) },
    chmodSync: (path, mode) => fs.chmodSync(at(path), mode)
  }
  const data = { home: '/usr/lib/jvm/orivon', program: { url: 'java.wasm', sha256: 'ab'.repeat(32) }, release: 'JAVA_VERSION="27"\n', files: [], jars: [], appPath: '/orivon/app' }
  assert.equal(layHome(data, files), LAID_HOME)
  const java = at(`${LAID_HOME}/bin/java`)
  fs.accessSync(java, fs.constants.X_OK)
  assert.equal(fs.readFileSync(at(`${LAID_HOME}/release`), 'utf8'), data.release)
  const ran = spawnSync(java, ['-version'], { encoding: 'utf8' })
  assert.equal(ran.status, 126)
  assert.match(ran.stderr, /started by the page's code/)
  const first = written
  layHome(data, files)
  assert.equal(written, first)
  layHome({ ...data, program: { url: 'java.wasm', sha256: 'cd'.repeat(32) } }, files)
  assert.ok(written > first)
  assert.equal(layHome(data, { existsSync: () => false, mkdirSync: () => { throw new Error('not allowed') } }), LAID_HOME)
  const env = startOf(data, [], { env: { JAVA_HOME: LAID_HOME, PATH: `/usr/bin:/bin:${LAID_HOME}/bin` } }, 'https://a.invalid', 'en')[2].env
  assert.equal(env.JAVA_HOME, data.home)
  assert.equal(env.PATH, `/usr/bin:/bin:${data.home}/bin`)
})

test('the locale Java starts with is the language of the browser, unless the app names one', () => {
  assert.equal(localeOf('it-IT'), 'it_IT.UTF-8')
  assert.equal(localeOf('en'), 'en.UTF-8')
  assert.equal(localeOf('zh-Hant-TW'), 'zh_TW.UTF-8')
  assert.equal(localeOf(undefined), undefined)
  assert.equal(localeOf('x-own'), undefined)
  const data = { home: '/usr/lib/jvm/orivon', program: { url: 'java.wasm', sha256: '0' }, files: [], jars: [], appPath: '/orivon/app' }
  const lang = (env) => startOf(data, [], { env }, 'https://a.invalid', 'fr-FR')[2].env.LANG
  assert.equal(lang({}), 'fr_FR.UTF-8')
  assert.equal(lang({ LANG: 'C.UTF-8' }), 'C.UTF-8')
  assert.equal(lang({ LC_ALL: 'C' }), undefined)
})

test('a Class-Path written over several lines', () => {
  assert.deepEqual(classPathOf('Manifest-Version: 1.0\r\nClass-Path: a.jar lib/b\r\n .jar c.jar\r\n\r\nName: x\r\nClass-Path: no.jar\r\n'), ['a.jar', 'lib/b.jar', 'c.jar'])
})

test('the manifest asks for the files, a shared memory and only what is written', () => {
  assert.deepEqual(manifestOf({}), { crossOriginIsolated: true, capabilities: { fs: {} } })
  const bad = readSettings('/nowhere', { show: 'https://example.com/', jars: 'x', other: 1 })
  assert.deepEqual(bad.findings.map((one) => one.level).sort(), ['problem', 'problem', 'warning'])
})

test('the frame shows the program\'s own port, whatever its path looks like', () => {
  for (const path of ['/console?x=1', '//other.example/x', '/\\other.example/x', '/..//other.example']) {
    const { hostname, port } = new URL(frameAddress(webPage(`http://localhost:7657${path}`)))
    assert.deepEqual([hostname, port], ['app.localhost', '7657'], path)
  }
})

test('a library of the site covers the one a jar carries for a computer', () => {
  assert.equal(libraryName('org/sqlite/native/Linux/x86_64/libsqlitejdbc.so'), 'libsqlitejdbc')
  assert.equal(libraryName('sqlite-3.55-0f1-libsqlitejdbc.so'), 'libsqlitejdbc')
  assert.equal(libraryName('natives/libz.so.1.3'), 'libz')
  assert.equal(libraryName('jna1234.tmp'), undefined)
})

test('a setting that cannot mean what was written is said', () => {
  const said = (options) => readSettings('/nowhere', options).findings.map((one) => `${one.level}: ${one.what}`)
  for (const vmArgs of [['Main'], ['-jar'], ['hello', '-Xmx1g']]) assert.match(said({ vmArgs })[0] ?? '', /^problem: "orivon-jvm"\.vmArgs/, JSON.stringify(vmArgs))
  for (const vmArgs of [[], ['-Xmx1g'], ['--add-opens', 'java.base/java.lang=ALL-UNNAMED'], ['@options']]) assert.deepEqual(said({ vmArgs }), [], JSON.stringify(vmArgs))
  const root = temporary()
  writeFiles(root, { 'package.json': JSON.stringify({ 'orivon-jvm': 'app.jar' }), 'lib/a.txt': '' })
  assert.match(readSettings(root).findings[0]?.what ?? '', /^"orivon-jvm" is "app\.jar": settings such as/)
  writeFiles(root, { 'package.json': '{}' })
  assert.match(readSettings(root, { jar: 'lib' }).findings[0]?.what ?? '', /not of a folder/)
  for (const jar of ['./app.jar', 'lib/../app.jar', join(root, 'app.jar')]) assert.equal(readSettings(root, { jar }).settings.jar, 'app.jar', jar)
  assert.equal(readSettings(root, { jar: '../app.jar' }).settings.jar, '../app.jar')
})

test('a folder outside the project is refused without being looked through', () => {
  const root = temporary()
  writeFiles(root, { 'project/package.json': '{}', 'other/a.jar': '', 'other/b.txt': '' })
  const dir = join(root, 'project')
  for (const found of [findFiles(dir, { files: ['..'] }, []), findJars(dir, { jars: ['../other'] }, [])]) {
    assert.deepEqual(found.findings.map((one) => one.what.includes('outside the project')), [true])
  }
})

test('a working folder that is not there is missed, but not one the site ships files in', () => {
  const data = { appPath: '/orivon/app', jars: [{ path: 'lib/a.jar' }] }
  const none = () => false
  assert.ok(missingCwd(data, '/orivon/app/nothere', none))
  for (const cwd of ['/orivon/app', '/orivon/app/lib', '/tmp/x']) assert.ok(!missingCwd(data, cwd, none), cwd)
  assert.ok(!missingCwd(data, '/orivon/app/made', () => true))
})

test('a program that asks for something by a string gets the module that has it', () => {
  // A class file that is only a constant pool: the call of `method` of `type`, and the strings.
  const calling = (type, method, strings = []) => {
    const pool = []
    const add = (bytes) => { pool.push(Buffer.from(bytes)); return pool.length }
    const utf = (text) => add([1, 0, Buffer.byteLength(text), ...Buffer.from(text)])
    const owner = add([7, 0, utf(type)])
    add([10, 0, owner, 0, add([12, 0, utf(method), 0, utf('()V')])])
    for (const text of strings) add([8, 0, utf(text)])
    return Buffer.concat([Buffer.from([0xca, 0xfe, 0xba, 0xbe, 0, 0, 0, 61, 0, pool.length + 1]), ...pool])
  }
  const root = temporary()
  const of = (bytes) => { const jar = join(root, 'a.jar'); makeJar(jar, { 'Main.class': bytes }); return modulesByName([jar]).sort() }
  assert.deepEqual(of(calling('java/nio/charset/Charset', 'forName')), ['jdk.charsets'])
  assert.deepEqual(of(calling('javax/tools/ToolProvider', 'getSystemJavaCompiler')), ['jdk.compiler'])
  assert.deepEqual(of(calling('java/util/spi/ToolProvider', 'findFirst', ['jar', 'x'])), ['jdk.jartool'])
  assert.deepEqual(of(calling('javax/naming/InitialContext', '<init>', ['dns://host/name'])), ['jdk.naming.dns'])
  assert.deepEqual(of(calling('java/security/Security', 'getProvider', ['XMLDSig'])), ['java.xml.crypto'])
  assert.deepEqual(of(calling('java/nio/charset/StandardCharsets', 'x', ['jar', 'dns:'])), [])
})

test('the jars a fat jar holds are read with it', () => {
  const root = temporary()
  const inner = join(root, 'inner.jar')
  const native = 'linux/libq.so'
  // A class file of release 21 that names java.sql.Date.
  const name = Buffer.from('java/sql/Date')
  const type = Buffer.concat([Buffer.from([0xca, 0xfe, 0xba, 0xbe, 0, 0, 0, 65, 0, 3, 1, 0, name.length]), name, Buffer.from([7, 0, 1])])
  makeJar(inner, { 'lib/Q.class': type, [native]: 'x' })
  const outer = join(root, 'outer.jar')
  makeJar(outer, { 'BOOT-INF/classes/app/Main.class': classHead(61), 'BOOT-INF/lib/inner.jar': readFileSync(inner) })
  const facts = inspect(outer)
  assert.deepEqual([facts.natives, facts.newest], [[native], 65])
  assert.ok(packagesNamed(outer).includes('java.sql'))
})

test('a jar that also plays films may show its windows, one without its toolkit may not', { skip: process.env.JAVA_HOME_IMAGE === undefined && 'JAVA_HOME_IMAGE names no Java' }, () => {
  const image = readFileSync(join(process.env.JAVA_HOME_IMAGE, 'lib/modules'))
  // A class whose constant pool is the names it uses, each a CONSTANT_Utf8.
  const naming = (...names) => {
    const head = Buffer.from(classHead(61))
    head.writeUInt16BE(names.length + 1, 8)
    return Buffer.concat([head, ...names.map((name) => Buffer.concat([Buffer.from([1, 0, name.length]), Buffer.from(name)]))])
  }
  const said = (show, ...names) => {
    const folder = temporary()
    makeJar(join(folder, 'a.jar'), { 'META-INF/MANIFEST.MF': 'Main-Class: app.Main\n', 'app/Main.class': naming(...names) })
    return checkProgram([{ path: 'a.jar', file: join(folder, 'a.jar') }], { show }, image).filter((one) => /does not have/.test(one.what))
  }
  const films = ['javafx/scene/media/MediaPlayer', 'javafx/scene/web/WebView']
  assert.deepEqual(said('window', 'javafx/application/Application', ...films).map((one) => one.level), ['warning'])
  assert.deepEqual(said('window', ...films, 'javafx/nowhere/Stage').map((one) => one.level), ['problem'])
})
