// The addresses the page answers itself: a packed file, and the step that readies the app's own files.
import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { mkdirSync, mkdtempSync, promises, readFileSync, rmSync, statSync, unlinkSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { test } from 'node:test'
import { gzipSync } from 'node:zlib'
import { copyWritable, prepareStep, packedFile } from '../runtime/site-files.js'

const sha = (bytes) => createHash('sha256').update(bytes).digest('hex')
const full = (url) => new URL(url, 'http://localhost').href

/** The site: its files by their path. */
function site (t, files) {
  const asked = []
  const real = globalThis.fetch
  // Before the module's first use in this process, which takes `fetch` as it stands then.
  globalThis.fetch = async (input) => {
    asked.push(new URL(input).pathname)
    const body = files[new URL(input).pathname]
    return body === undefined ? new Response('', { status: 404 }) : new Response(body)
  }
  t.after(() => { globalThis.fetch = real; delete globalThis[Symbol.for('orivon.jvm.answers')] })
  return asked
}

test('a packed file is answered unpacked, at an address of its own', async (t) => {
  const text = 'the file '.repeat(1000)
  site(t, { '/m.gz': gzipSync(text), '/broken.gz': gzipSync(text).subarray(0, 30) })
  const file = packedFile({ path: '/m', url: '/m.gz', sha256: 'a', gzip: true })
  assert.equal(file.url, '/m.gz?orivon-unpacked')
  assert.equal('gzip' in file, false)
  assert.equal(await (await fetch(full(file.url))).text(), text)
  const broken = full(packedFile({ path: '/b', url: '/broken.gz', sha256: 'a', gzip: true }).url)
  await assert.rejects(fetch(broken), /could not be unpacked, so it is damaged or did not arrive whole/)
  assert.equal((await fetch(full(packedFile({ path: '/n', url: '/none.gz', sha256: 'a', gzip: true }).url))).status, 404)
  assert.deepEqual(packedFile({ path: '/p', url: '/p', sha256: 'b' }), { path: '/p', url: '/p', sha256: 'b' })
})

test('writable files are copied once: a change is kept, and a removed one stays removed', async (t) => {
  const root = mkdtempSync(join(tmpdir(), 'orivon-jvm-writable-'))
  t.after(() => rmSync(root, { recursive: true, force: true }))
  const asked = site(t, { '/app/data/a.txt': 'one', '/app/data/deep/b.txt': 'two', '/java.wasm': '' })
  const listed = (path, text) => ({ path, url: `/app/${path}`, sha256: sha(text) })
  const data = { appPath: root, program: { url: '/java.wasm' }, writable: [listed('data/a.txt', 'one'), listed('data/deep/b.txt', 'two')] }
  // The step is made before `fetch` is named: making it is what has the page answer.
  const step = (of) => full(prepareStep(of, promises).url)
  const run = async () => { const url = step(data); return await (await fetch(url)).text() }
  await run()
  assert.equal(readFileSync(join(root, 'data/deep/b.txt'), 'utf8'), 'two')
  // A folder that only read-only files make is made too, so the program can create a file in it.
  await (await fetch(step({ ...data, writable: undefined, read: [{ path: 'conf/x/a', url: '/app/conf/x/a' }] }))).text()
  assert.ok(statSync(join(root, 'conf/x')).isDirectory())
  writeFileSync(join(root, 'data/a.txt'), 'changed')
  unlinkSync(join(root, 'data/deep/b.txt'))
  asked.length = 0
  await run()
  assert.equal(readFileSync(join(root, 'data/a.txt'), 'utf8'), 'changed')
  assert.throws(() => readFileSync(join(root, 'data/deep/b.txt')))
  assert.deepEqual(asked, [])
  const added = { ...data, writable: [...data.writable, listed('data/c.txt', 'other')] }
  const url = step(added)
  await assert.rejects(fetch(url), /writable files could not be copied: data\/c\.txt could not be read: the site answered 404/)
})

test('two tabs that open together copy a writable file once, and neither undoes what a program changed', async (t) => {
  const root = mkdtempSync(join(tmpdir(), 'orivon-jvm-writable-'))
  t.after(() => rmSync(root, { recursive: true, force: true }))
  site(t, { '/app/state/db': 'shipped' })
  // The browser's locks, which Node 24 has too and an older one does not.
  let last = Promise.resolve()
  const own = Object.getOwnPropertyDescriptor(globalThis, 'navigator')
  Object.defineProperty(globalThis, 'navigator', { configurable: true, value: { locks: { request: async (name, run) => { last = last.then(run); return await last } } } })
  t.after(() => { if (own === undefined) delete globalThis.navigator; else Object.defineProperty(globalThis, 'navigator', own) })
  const files = [{ path: 'state/db', url: '/app/state/db', sha256: sha('shipped') }]
  const target = join(root, 'state/db')
  // The first tab's program writes as soon as its copy is made, while the second is under way.
  const first = copyWritable(promises, root, files).then(() => { writeFileSync(target, 'changed') })
  await Promise.all([first, copyWritable(promises, root, files)])
  assert.equal(readFileSync(target, 'utf8'), 'changed')
})

test('a list of copied files that something else wrote over is begun again', async (t) => {
  const root = mkdtempSync(join(tmpdir(), 'orivon-jvm-writable-'))
  t.after(() => rmSync(root, { recursive: true, force: true }))
  site(t, { '/app/db': 'shipped' })
  const files = [{ path: 'db', url: '/app/db', sha256: sha('shipped') }]
  for (const text of ['{}', '7', '["db"', '']) {
    mkdirSync(join(root, '.orivon-jvm'), { recursive: true })
    writeFileSync(join(root, '.orivon-jvm/copied.json'), text)
    await copyWritable(promises, root, files)
    assert.equal(readFileSync(join(root, 'db'), 'utf8'), 'shipped')
  }
})
