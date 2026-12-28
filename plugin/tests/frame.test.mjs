// A program's own web page: the stand-in serves it on the computer running the tests, and the site's page puts it in a
// frame of the app's (a `<webview>`, which Chromium alone does not have, so only what the page asks of it is held here).
import assert from 'node:assert/strict'
import { spawn } from 'node:child_process'
import { join } from 'node:path'
import { test } from 'node:test'
import { appJar, build, project, standIn } from './support.mjs'
import { fileURLToPath } from 'node:url'
import { open } from './browser.mjs'

const SHIM = process.env.SHIM ?? fileURLToPath(new URL('../../../orivon-shim', import.meta.url))

test('the stand-in serves a page over HTTP on the host', async () => {
  const child = spawn(process.execPath, ['--experimental-wasm-exnref', join(SHIM, 'scripts/wasix-run.mjs'), join(standIn(), 'java.wasm'), '-Dstandin.serve=17657', '-Dstandin.requests=1'])
  let out = ''
  const ended = new Promise((resolve) => child.on('close', resolve))
  await new Promise((resolve, reject) => {
    child.stdout.on('data', (data) => { out += data; if (out.includes('@listening 17657')) resolve() })
    ended.then(() => reject(new Error(out)))
  })
  const answer = await fetch('http://127.0.0.1:17657/')
  assert.match(await answer.text(), /stand-in serves/)
  assert.equal(await ended, 0)
})

test('"show": an address puts the page of the program in a frame at an address of its own', async () => {
  const root = project({}, { 'orivon-jvm': { jar: 'app.jar', show: 'http://127.0.0.1:7657/console?x=1', vmArgs: ['-Dstandin.stdin=1'] } })
  appJar(root)
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  const { page, close } = await open(join(root, 'dist'))
  try {
    await page.waitForSelector('#show webview', { state: 'attached', timeout: 60_000 })
    // The frame starts empty, and the page of the program is asked for until it loads.
    assert.equal(await page.getAttribute('#show webview', 'src'), 'about:blank')
    await page.evaluate(() => {
      const view = document.querySelector('#show webview')
      globalThis.asked = []
      view.loadURL = async (url) => { globalThis.asked.push(url); if (globalThis.asked.length < 3) throw new Error('ERR_FAILED') }
      view.dispatchEvent(new Event('did-finish-load'))
    })
    await page.waitForFunction(() => document.getElementById('status').textContent === 'Waiting for the program to serve on port 7657...')
    await page.waitForFunction(() => document.getElementById('status').textContent === 'The program serves on port 7657.')
    assert.deepEqual(await page.evaluate(() => globalThis.asked), Array(3).fill('http://app.localhost:7657/console?x=1'))
  } finally {
    await close()
  }
})
