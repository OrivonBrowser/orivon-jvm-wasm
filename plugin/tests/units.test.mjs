// The parts that need no site: the reading of a command line, and the start it makes.
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { javaLine } from '../runtime/command-line.js'
import { argumentsOf, filesOf, isJava, localeOf, startOf } from '../runtime/java.js'
import { classPathOf, libraryName } from '../jars.js'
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
  for (const line of ['echo java', 'ls | grep jar', 'javac A.java', 'cd x && ls']) assert.equal(javaLine(line, env), undefined, line)
})

test('the arguments and files of a start', () => {
  assert.deepEqual(argumentsOf({}, ['-jar', 'a.jar']), ['-XX:+UseSerialGC', '-Xmx512m', '-Xss1m', '-XX:-UsePerfData', '-jar', 'a.jar'])
  assert.ok(!argumentsOf({}, ['-XX:+UseG1GC']).includes('-XX:+UseSerialGC'))
  const file = (url) => ({ url, sha256: url })
  const data = { home: '/usr/lib/jvm/orivon', appPath: '/orivon/app', program: file('p'), files: [{ path: '/usr/lib/jvm/orivon/lib/modules', ...file('m') }], jars: [{ path: 'lib/a.jar', ...file('a') }] }
  assert.deepEqual(filesOf(data, '/orivon/app/sub', ['-cp', 'lib/a.jar:x', 'Main']).map((one) => one.path), [
    '/orivon/app/usr/lib/jvm/orivon/bin/java', '/orivon/app/usr/lib/jvm/orivon/lib/modules', '/orivon/app/lib/a.jar', '/orivon/app/sub/lib/a.jar'
  ])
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
