// The same programs on desktop Java, started by Node's own `child_process` as a page starts ours: what each case is held to.
import { spawn } from 'node:child_process'
import { mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
const { DESKTOP_JAVA, SITES } = process.env
const { JAVA_TOOL_OPTIONS, _JAVA_OPTIONS, JDK_JAVA_OPTIONS, ...env } = process.env

/** Starts it, sends `signal` once it said `after`, and answers how it ended within `ms`: `{ code, signal, out }`, or `{ never: true }`. */
export async function desktop (main, args, { after, signal, ms = 6000, vm = [] } = {}) {
  const child = spawn(join(DESKTOP_JAVA, 'bin/java'), ['-Xmx512m', '-Xss1m', ...vm, '-cp', join(SITES, 'life/life.jar'), main, ...args.map(String)], { env, cwd: mkdtempSync(join(tmpdir(), 'life-')) })
  let out = '', err = '', dump = false
  child.stdout.setEncoding('utf8').on('data', (text) => { dump ||= text.includes('Full thread dump'); out = (out + text).slice(-400_000); if (after !== undefined && out.includes(after) && signal !== undefined) { const sent = signal; signal = undefined; setTimeout(() => { child.kill(sent) }, 300) } })
  child.stderr.setEncoding('utf8').on('data', (text) => { err += text })
  return await new Promise((resolve) => {
    let timer
    child.on('close', (code, signal) => { clearTimeout(timer); resolve({ code, signal, out, err, dump }) })
    timer = setTimeout(() => { child.removeAllListeners('close'); child.on('close', () => { resolve({ never: true, out, err, dump }) }); child.kill('SIGKILL') }, ms + 3000)
  })
}
