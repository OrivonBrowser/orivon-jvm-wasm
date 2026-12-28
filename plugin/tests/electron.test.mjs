// An Electron app whose main process starts `java`, built unchanged and opened in Chromium: the start of an app that
// was never written for this.
import assert from 'node:assert/strict'
import { join } from 'node:path'
import { test } from 'node:test'
import { appJar, build, project } from './support.mjs'
import { open } from './browser.mjs'

const MAIN = `const { app, BrowserWindow } = require('electron')
const { exec, spawn } = require('child_process')
const path = require('path')
app.whenReady().then(() => {
  new BrowserWindow().loadFile('index.html')
  let out = ''
  const child = spawn('java', ['-jar', path.join(__dirname, 'app.jar')])
  child.stdout.on('data', (data) => { out += data })
  child.on('close', (code) => console.log('JAVA-ENDED ' + code + '\\n' + out))
  exec('java -version', (error, stdout, stderr) => console.log('EXEC ' + (error ? error.message : 'ok') + '\\n' + stderr))
})
`

test('an Electron app that spawns java from its main process works unchanged', async () => {
  const root = project({
    'orivon.json': '{ "id": "org.example.el", "name": "El", "electron": { "main": "main.js", "page": "index.html" }, "gate": "off" }',
    'main.js': MAIN,
    'index.html': '<!doctype html><title>El</title><h1>hi</h1>\n'
  })
  appJar(root)
  const made = build(root)
  assert.equal(made.code, 0, made.text)
  const { page, lines, close } = await open(join(root, 'dist-orivon'))
  try {
    const said = async (start) => {
      for (let tries = 0; tries < 600; tries++) {
        const found = lines.find((line) => line.startsWith(`log: ${start}`))
        if (found !== undefined) return found
        await page.waitForTimeout(100)
      }
      throw new Error(`nothing said "${start}":\n${lines.join('\n')}`)
    }
    const ended = await said('JAVA-ENDED')
    assert.match(ended, /^log: JAVA-ENDED 0\n@arg \/usr\/lib\/jvm\/orivon\/bin\/java\n/)
    assert.match(ended, /@arg \/orivon\/app\/\.orivon\/install\/app\/app\.jar\n/)
    assert.match(ended, /@file \/orivon\/app\/\.orivon\/install\/app\/app\.jar \d+ /)
    assert.match(await said('EXEC'), /^log: EXEC ok\nopenjdk version "27"/)
  } finally {
    await close()
  }
})
