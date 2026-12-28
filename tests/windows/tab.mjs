// SPDX-License-Identifier: MIT
// A Java program in the page itself: a site built by orivon-sdk with this plugin around one jar, open in Chromium, with
// the page's stand-in for Orivon that plugin/tests/browser.mjs has. Needs a dist (ORIVON_JVM_DIST: scripts/dist.sh wrote
// it), orivon-sdk (ORIVON_SDK) and PLAYWRIGHT.
import { copyFileSync, mkdirSync } from 'node:fs'
import { basename, dirname, join } from 'node:path'
import { ChromeDesk } from './desk.mjs'

/** { desk, java, faults(), close() }; `java` answers as runOnHost's does. */
export async function runInTab ({ jar, jars = [], files = {}, vm = [], args = [], options }) {
  if (!process.env.ORIVON_JVM_DIST) throw new Error('ORIVON_JVM_DIST is not set: the folder scripts/dist.sh wrote')
  const { project, sdk } = await import('../../plugin/tests/support.mjs')
  const { open } = await import('../../plugin/tests/browser.mjs')
  const root = project(files, { 'orivon-jvm': { jar: 'app.jar', show: 'window', args, vmArgs: vm, nativeLibraries: 'optional', ...(jars.length ? { jars: jars.map((each) => `lib/${basename(each)}`) } : {}) } })
  copyFileSync(jar, join(root, 'app.jar'))
  for (const each of jars) { mkdirSync(join(root, 'lib'), { recursive: true }); copyFileSync(each, join(root, 'lib', basename(each))) }
  const built = sdk(root, ['build'], { ORIVON_JVM_DIST: process.env.ORIVON_JVM_DIST })
  if (built.code !== 0) throw new Error(`orivon-sdk build: ${built.text}`)
  const site = await open(join(root, 'dist'))
  const { width = 1000, height = 700, scale = 100 } = options
  await site.page.context().grantPermissions(['clipboard-read', 'clipboard-write'])
  await site.page.setViewportSize({ width, height: height + 200 })
  if (scale !== 100) {
    // The program has started by now: it is as if its window were taken to this screen.
    const cdp = await site.page.context().newCDPSession(site.page)
    await cdp.send('Emulation.setDeviceMetricsOverride', { width: width + 1, height: height + 200, deviceScaleFactor: scale / 100, mobile: false })
  }
  // The windows' part of the page, as large as the test wants it; the rest is the program's output.
  await site.page.addStyleTag({ content: `#show { position: fixed !important; left: 0; top: 0; width: ${width}px !important; height: ${height}px !important; z-index: 9 }` })
  const desk = new ChromeDesk(site.page, options)
  desk.inTab = true
  await desk.watchPixels()
  let said = { out: '', err: '', status: '' }, ended
  const over = new Promise((resolve) => { ended = resolve })
  const look = async () => {
    const now = await site.page.evaluate(() => ({
      out: [...document.querySelectorAll('#output > span:not(.error)')].map((s) => s.textContent).join(''),
      err: [...document.querySelectorAll('#output > span.error')].map((s) => s.textContent).join(''),
      status: document.getElementById('status').textContent,
    })).catch(() => null)
    if (now === null) return ended({ code: null, signal: 'the page closed' })
    said = now
    const code = /^Java ended with code (\d+)/.exec(now.status)
    if (code || now.status.startsWith('Java ended.')) { desk.gone = true; return ended({ code: code ? Number(code[1]) : 0, signal: null }) }
    setTimeout(look, 50)
  }
  void look()
  return {
    desk,
    java: { output: () => said.out, errors: () => said.err, ended: over, close () {} },
    faults: () => site.lines.filter((line) => /^(error|pageerror)/.test(line)),
    lines: site.lines,
    close: site.close,
  }
}
