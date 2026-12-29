#!/usr/bin/env node
// Runs one Java program in a tab of Orivon, for tests/launch.sh and tests/java.sh: standard input, output, error and the exit
// status are the program's, and the files it leaves come back to where it was given them. 124: the time ran out. 125: the tab died
// or Java did not start, said on standard error as `[tab] ...`.
//   client.mjs --root <folder> [--seconds <n>] [--cwd </work>] [--site </app>]... [--only <path>]... [--env K=V]... [--log <file>] -- <java arguments>
//   client.mjs --stop | --count | --state        (--state: the folder of its logs)
// <folder> is the program's `/`. What lies below a --site path is given as files the site ships, which are read-only; everything
// else as the site's own files. With --only, nothing but those paths is given. JAVA_WASM, JAVA_HOME_IMAGE and JSPAWNHELPER name the
// Java, ORIVON the browser. LAUNCH_TAB_FRESH=1: a new tab for this program alone. TAB_LOG=<file> takes a line about each run.
import { appendFileSync, chmodSync, closeSync, existsSync, mkdirSync, openSync, rmSync, symlinkSync, utimesSync, writeFileSync, writeSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { askedOf } from './asked.mjs'
import { address, filesOf, javaPaths, pause, runInTab, serverSocket, state, windows } from './session.mjs'
import { lines, send } from './wire.mjs'

const words = process.argv.slice(2)
const command = ['--stop', '--count', '--state'].includes(words[0]) ? words[0].slice(2) : 'run'
const { asked, args } = askedOf(command === 'run' ? words : [])

if (command === 'state') { console.log(state); process.exit(0) }
if (command !== 'run') {
  const found = await serverSocket(false)
  if (found === undefined) { console.log('no server runs'); process.exit(0) }
  lines(found.socket, (message) => { console.log(JSON.stringify(message, null, 1)) })
  void send(found.socket, { token: found.token, [command]: true })
  await new Promise((resolve) => { found.socket.on('close', resolve) })
  if (command === 'stop') for (let n = 0; n < 200 && existsSync(address); n++) await pause(50)
  process.exit(0)
}

// ---- The run

const root = resolve(asked.root)
const real = (path) => join(root, path)
const { files, sources } = filesOf(root, asked)
const began = Date.now()

/** What the program left, put where it would be had it run here. */
const modes = new Map()
const notes = []
function left (message) {
  const path = message.path === undefined ? undefined : real(message.path)
  if (message.left === 'dir') mkdirSync(path, { recursive: true })
  else if (message.left === 'link') { rmSync(path, { force: true, recursive: true }); mkdirSync(dirname(path), { recursive: true }); symlinkSync(message.target, path) }
  else if (message.left === 'file') {
    if (message.offset === 0) { mkdirSync(dirname(path), { recursive: true }); rmSync(path, { force: true, recursive: true }); writeFileSync(path, '') }
    const handle = openSync(path, 'r+')
    writeSync(handle, Buffer.from(message.data, 'base64'), 0, undefined, message.offset)
    closeSync(handle)
    utimesSync(path, message.mtime / 1000, message.mtime / 1000)
    modes.set(path, message.mode)
  } else if (message.left !== undefined) notes.push(`not copied back: ${JSON.stringify(message)}`)
  for (const gone of message.gone ?? []) rmSync(real(gone), { force: true, recursive: true })
}

const outputs = [undefined, process.stdout, process.stderr]
process.stdout.on('error', () => process.exit(141))
// This process told to end takes its connection with it, which ends the program.
for (const [signal, status] of [['SIGTERM', 143], ['SIGINT', 130], ['SIGHUP', 129]]) process.on(signal, () => { process.exit(status) })

const { end, log } = await runInTab({
  files, args, cwd: asked.cwd, env: asked.env,
  limit: Number(asked.seconds), fresh: process.env.LAUNCH_TAB_FRESH === '1', java: javaPaths(root)
}, {
  sources,
  left,
  out: (fd, bytes) => outputs[fd].write(bytes) ? undefined : new Promise((resolve) => { outputs[fd].once('drain', resolve) }),
  input: (give) => {
    process.stdin.on('data', (data) => { process.stdin.pause(); void give(data).then(() => { process.stdin.resume() }) })
    for (const event of ['end', 'error']) process.stdin.on(event, () => { void give(null) })
  }
})
if (!windows) for (const [path, mode] of modes) chmodSync(path, mode)
if (asked.log !== undefined) appendFileSync(asked.log, `${args.join(' ').slice(0, 2000)}\n${log}\n${notes.map((note) => `${note}\n`).join('')}`)
if (process.env.TAB_LOG !== undefined) appendFileSync(process.env.TAB_LOG, `${end} ${Date.now() - began} ms ${log.split('\n')[0]} ${args.slice(-4).join(' ')}\n`)
for (const stream of [process.stdout, process.stderr]) await new Promise((resolve) => { stream.write('', () => { resolve() }) })
process.exit(end)
