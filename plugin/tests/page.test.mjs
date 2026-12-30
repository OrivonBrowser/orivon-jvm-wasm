// The built sample sites in Chromium: the page starts the stand-in for Java as INTERFACES J3 says, and what it prints is
// read back. Needs playwright's Chromium.
import assert from 'node:assert/strict'
import { join } from 'node:path'
import { test } from 'node:test'
import { appJar, build, project } from './support.mjs'
import { open } from './browser.mjs'

const HOME = '/usr/lib/jvm/orivon'

async function outputOf (page, done) {
  await page.waitForFunction(done, undefined, { timeout: 60_000 })
  return await page.locator('#output').innerText()
}

test('no code: the console page starts the jar and shows what it prints, and takes input', async () => {
  const root = project({}, { 'orivon-jvm': { jar: 'app.jar', args: ['-hello'], vmArgs: ['-Dstandin.stdin=1', '-Dstandin.spawn=1'] } })
  appJar(root)
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  const { page, lines, close } = await open(join(root, 'dist'))
  try {
    await page.waitForFunction(() => document.getElementById('output').textContent.includes('@env PWD'), undefined, { timeout: 60_000 })
    await page.fill('#line', 'end')
    await page.press('#line', 'Enter')
    const text = await outputOf(page, () => document.getElementById('status').textContent === 'Java ended.')
    const said = text.split('\n')
    // The first start's own lines, before what it starts itself says.
    const args = said.slice(0, said.findIndex((line) => line.startsWith('@env '))).map((line) => line.slice(5))
    assert.deepEqual(args, [`${HOME}/bin/java`, '-Xmx512m', '-Xss1m', '-XX:-UsePerfData', '-Dstandin.stdin=1', '-Dstandin.spawn=1', '-jar', 'app.jar', '-hello'], text)
    assert.ok(said.includes(`@env JAVA_HOME=${HOME}`), text)
    assert.ok(said.includes('@env PWD=/orivon/app'), text)
    assert.ok(said.includes('@cwd /orivon/app'), text)
    assert.match(text, /^@file app\.jar \d+ \d+$/m)
    assert.match(text, new RegExp(`^@file ${HOME}/lib/modules 1048576 \\d+$`, 'm'))
    assert.ok(said.includes('@java-home-program there'), text)
    assert.ok(said.includes('@jspawnhelper there'), text)
    assert.ok(said.includes('@spawn ended 0'), text)
    assert.ok(said.includes('@stdin end'), text)
    assert.ok(said.includes('@done'), text)
  } catch (error) {
    console.error(lines.join('\n'))
    throw error
  } finally {
    await close()
  }
})

test('no code: a program that ends with a code is an error that shows its last lines', async () => {
  const root = project({}, { 'orivon-jvm': { jar: 'app.jar', vmArgs: ['-Dstandin.exit=3'] } })
  appJar(root)
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  const { page, close } = await open(join(root, 'dist'))
  try {
    await page.waitForFunction(() => document.getElementById('status').className === 'failed', undefined, { timeout: 60_000 })
    const status = await page.locator('#status').innerText()
    assert.match(status, /^Java ended with code 3\./)
    assert.match(status, /Exception in thread "main": stand-in asked to end with 3/)
  } finally {
    await close()
  }
})

test('no code: what a program prints is text, a letter at a time too, and the page keeps up with it', async () => {
  const args = ['<img src=x id=pwn>', '\u001b]0;a title\u0007\u001b[31mred']
  const root = project({}, { 'orivon-jvm': { jar: 'app.jar', args, vmArgs: ['-Dstandin.flood=20000', '-Dstandin.exit=3'] } })
  appJar(root)
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  const { page, close } = await open(join(root, 'dist'))
  try {
    await page.waitForFunction(() => document.getElementById('status').className === 'failed', undefined, { timeout: 60_000 })
    const [text, status, images, pieces] = await page.evaluate(() => [document.getElementById('output').textContent, document.getElementById('status').textContent, document.querySelectorAll('img').length, document.getElementById('output').childNodes.length])
    assert.match(text, /^@arg <img src=x id=pwn>\n@arg red$/m)
    assert.equal(images, 0)
    assert.doesNotMatch(status, /\u001b/)
    assert.match(status, /x{99}<b>x{99}\n/)
    assert.ok(text.includes('x'.repeat(99)))
    assert.ok(pieces < 30, `${String(pieces)} pieces`)
  } finally {
    await close()
  }
})

test('no code: in a browser that is not Orivon the page says that Java needs it', async () => {
  const root = project({}, { 'orivon-jvm': { jar: 'app.jar' } })
  appJar(root)
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  // What the visitor gets after "Continue in this browser": the page's own script, with nothing of Orivon.
  const { page, lines, close } = await open(join(root, 'dist'), { orivon: false })
  try {
    await page.waitForFunction(() => document.getElementById('status')?.className === 'failed', undefined, { timeout: 60_000 })
    assert.equal(await page.locator('#status').innerText(), 'Java was not started: it needs Orivon. This browser gives a site no sockets and no files.')
    assert.deepEqual(lines.filter((line) => line.startsWith('pageerror')), [])
  } finally {
    await close()
  }
})

test('"single": a second tab starts nothing while the first runs, and runs once it is gone', async () => {
  const root = project({}, { 'orivon-jvm': { jar: 'app.jar', vmArgs: ['-Dstandin.stdin=1'], single: true } })
  appJar(root)
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  const { page, close } = await open(join(root, 'dist'))
  try {
    const running = () => document.getElementById('status').textContent === 'Java is running.'
    await page.waitForFunction(running, undefined, { timeout: 60_000 })
    await page.reload()
    await page.waitForFunction(running, undefined, { timeout: 60_000 })
    const second = await page.context().newPage()
    await second.goto(page.url())
    await second.waitForFunction(() => document.getElementById('status').className === 'failed', undefined, { timeout: 60_000 })
    assert.match(await second.locator('#status').innerText(), /already runs in another tab/)
    await page.close()
    await second.reload()
    await second.waitForFunction(() => document.getElementById('status').className !== 'failed' && document.getElementById('status').textContent !== '', undefined, { timeout: 60_000 })
  } finally {
    await close()
  }
})

test('unchanged code: spawn, execFile, exec and java() all start it', async () => {
  const script = `import { spawn, execFile, exec } from 'child_process'
import * as cp from 'node:child_process'
import { java } from 'orivon-jvm-wasm'
const done = (name, text) => { const line = document.createElement('pre'); line.id = name; line.textContent = text; document.body.append(line) }
const collect = (name, child) => { let out = ''; child.stdout.on('data', (d) => { out += d }); child.on('close', (code) => done(name, code + '\\n' + out)) }
collect('spawn', spawn('java', ['-jar', 'app.jar']))
collect('required', require('child_process').spawn(process.env.JAVA_HOME + '/bin/java', ['-jar', 'app.jar']))
const api = java(['-Dstandin.fd3=1', '-jar', 'app.jar'], { env: { FROM_APP: 'yes' } })
api.stdio[3].once('data', (data) => { done('descriptor', 'back ' + data); api.stdio[3].end('back ' + data) })
collect('api', api)
execFile('java', ['-version'], (error, out, err) => done('execfile', (error ? error.message : 'ok') + '\\n' + err))
exec('"$JAVA_HOME/bin/java" -version 2>&1', (error, out) => done('exec', (error ? error.message : 'ok') + '\\n' + out))
exec('echo shell still works', (error, out) => done('shell', out))
exec('java -jar app.jar | cat', (error) => done('refused', error.message))
`
  const root = project({
    'orivon.json': '{ "id": "org.example.code", "name": "Code", "framework": "html" }',
    'index.html': '<!doctype html><title>Code</title><body><script type="module" src="main.js"></script></body>\n',
    'main.js': script
  })
  appJar(root)
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  const { page, lines, close } = await open(join(root, 'dist'))
  try {
    const read = async (id) => await page.locator(`#${id}`).textContent({ timeout: 60_000 })
    for (const id of ['spawn', 'required', 'api']) assert.match(await read(id), /^0\n@arg \/usr\/lib\/jvm\/orivon\/bin\/java\n[\s\S]*@arg -jar\n@arg app\.jar\n[\s\S]*@done/, id)
    assert.match(await read('api'), /@env FROM_APP=yes/)
    assert.match(await read('descriptor'), /^back hello on 3/)
    assert.match(await read('execfile'), /^ok\nopenjdk version "27"/)
    assert.match(await read('exec'), /^ok\n[\s\S]*openjdk version "27"/)
    assert.equal((await read('shell')).trim(), 'shell still works')
    assert.match(await read('refused'), /no shell, so "\|" cannot be used/)
  } catch (error) {
    console.error(lines.join('\n'))
    throw error
  } finally {
    await close()
  }
})

test('a no: a site with its own code hears that it was not allowed, not that its manifest is wrong', async () => {
  const root = project({
    'orivon.json': '{ "id": "org.example.code", "name": "Code", "framework": "html" }',
    'index.html': '<!doctype html><title>Code</title><body><script type="module" src="main.js"></script></body>\n',
    'main.js': `import { spawn, exec } from 'child_process'
const done = (name, text) => { const line = document.createElement('pre'); line.id = name; line.textContent = text; document.body.append(line) }
const child = spawn('java', ['-jar', 'app.jar'])
child.on('error', (error) => done('spawn', error.code + ' ' + error.orivonCode + ' ' + error.message + ' pid ' + child.pid))
exec('java -version', (error) => done('exec', error.message))
`
  })
  appJar(root)
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  const { page, close } = await open(join(root, 'dist'), { allowed: false })
  try {
    for (const id of ['spawn', 'exec']) {
      const text = await page.locator(`#${id}`).textContent({ timeout: 60_000 })
      assert.match(text, /this site was not allowed what it asks for\. Answer the question/, id)
      assert.doesNotMatch(text, /in the app's manifest/, id)
    }
    assert.match(await page.locator('#spawn').textContent(), /^ENOENT denied spawn .* pid undefined$/)
  } finally {
    await close()
  }
})

test('a no: the page of a project with no code says so and starts nothing', async () => {
  const root = project({}, { 'orivon-jvm': { jar: 'app.jar', show: 'console' } })
  appJar(root)
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  const { page, close } = await open(join(root, 'dist'), { allowed: false })
  try {
    await page.waitForFunction(() => document.getElementById('status').className === 'failed', undefined, { timeout: 60_000 })
    assert.match(await page.locator('#status').innerText(), /^Java was not started: this site was not allowed what it asks for\./)
  } finally {
    await close()
  }
})
