// SPDX-License-Identifier: MIT
// Runs a WASIX program on Orivon's host ($SHIM) with a stream at descriptor 3, as `child.stdio[3]` is in a page: a
// Node-like two-way stream. Bundled as scripts/wasix-run.mjs bundles the host, which has no option for that stream.
import { mkdtempSync, readFileSync, writeFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'
import { pathToFileURL } from 'node:url'
import { Duplex } from 'node:stream'

let harness
async function load() {
  const shim = resolve(process.env.SHIM ?? 'missing-SHIM')
  const require = createRequire(join(shim, 'package.json'))
  const esbuild = require('esbuild')
  const folder = mkdtempSync(join(tmpdir(), 'orv-windows-host-'))
  await esbuild.build({ entryPoints: [join(shim, 'src/shim/wasix/tests/support/run-program.ts')], bundle: true, platform: 'node', format: 'esm', target: 'es2022', outfile: join(folder, 'harness.mjs'), logLevel: 'error', absWorkingDir: shim })
  process.env.ORIVON_WASIX_PACKAGED = join(shim, 'src/shim/wasix/programs')
  const { buildGuest } = await import(pathToFileURL(join(shim, 'src/shim/wasix/tests/support/guest-bundle.mjs')).href)
  writeFileSync(join(folder, 'guest.js'), await buildGuest(esbuild))
  return { module: await import(pathToFileURL(join(folder, 'harness.mjs')).href), guestSource: readFileSync(join(folder, 'guest.js'), 'utf8') }
}

/** `more`: other options of the host's runProgram (dir, cwd, path, args, onOutput). { stream, ended: Promise<{code, stdout}>, output() and errors(): what it has printed, close() ends it, signal(number) sends it one }. */
export async function runOnHost(file, args = [], env = [], more = {}) {
  harness ??= load()
  const { module, guestSource } = await harness
  let out = '', err = '', kernel
  let ipcReady
  const ipc = new Promise((r) => (ipcReady = r))
  const text = new TextDecoder()
  const take = (data) => {
    const said = text.decode(data, { stream: true })
    out += said
    more.onOutput?.(said)
  }
  const ended = module.runProgram(new Uint8Array(readFileSync(file)), {
    guestSource, ipc: true, args: [file, ...args], env: env.length ? env : ['ORIVON_JVM_WINDOWS=1'],
    stdout: take, stderr: (data) => {
      const said = Buffer.from(data).toString()
      err += said
      more.onErrors?.(said)
    },
    ...more,
    onStart: (running) => {
      kernel = running
      ipcReady(running.ipc)
    },
  })
  const page = await Promise.race([ipc, ended.then((r) => Promise.reject(new Error(`ended at once: ${r.code} ${out}`)))])
  const stream = new Duplex({
    read() {},
    write(chunk, encoding, done) { page.write(chunk).then(() => done(), done) },
    final(done) { page.end(); done() },
  })
  ;(async () => {
    for (;;) {
      const part = await page.read(1 << 16)
      if (!part.length) break
      stream.push(Buffer.from(part))
    }
    stream.push(null)
  })().catch((error) => stream.destroy(error))
  return { stream, ended: ended.then((r) => ({ ...r, stdout: out })), output: () => out, errors: () => err, close: () => kernel.close(), signal: (number) => kernel.sendSignal([...kernel.processes.values()][0], number) }
}
