// Runs the jar's whole program once, beside the server it dials, and prints what it printed:
//   node run.mjs <command that starts it> [arguments before the program's own]
// `node run.mjs $DESKTOP_JAVA/bin/java -jar tab.jar` is what desktop Java answers. The page's part is played here: the program's
// server is asked for its page, for an echo and to stop.
import { spawn } from 'node:child_process'
import { mkdtempSync, readFileSync, rmSync } from 'node:fs'
import { createServer } from 'node:net'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { startServer } from './server.mjs'

const [command, ...before] = process.argv.slice(2)
if (command === undefined) { console.error('usage: run.mjs <command> [arguments]'); process.exit(64) }
const server = await startServer()
const folder = mkdtempSync(join(tmpdir(), 'orivon-tab-jar-'))
// FILE: where the program's `/` is not this computer's.
const file = process.env.FILE ?? join(folder, 'note.txt')
const free = await new Promise((resolve) => { const probe = createServer().listen(0, '127.0.0.1', () => { const { port } = probe.address(); probe.close(() => { resolve(port) }) }) })
// Java prints a line for each of these where they are set, in the second program too.
for (const name of ['JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS']) delete process.env[name]
const child = spawn(command, [...before, 'all', String(free), String(server.tcp), String(server.udp), file], { stdio: ['ignore', 'pipe', 'inherit'] })
let text = ''
const listening = new Promise((resolve) => {
  child.stdout.on('data', (data) => { text += data; process.stdout.write(data); if (text.includes('listening on')) resolve(true) })
  child.on('close', () => { resolve(false) })
})
const ended = new Promise((resolve) => { child.on('close', resolve) })
if (await listening) {
  const at = `http://127.0.0.1:${free}`
  console.log(`page: ${await (await fetch(`${at}/`)).text()}`)
  console.log(`echo: ${await (await fetch(`${at}/echo?of=this`, { method: 'POST', body: 'a body' })).text()}`)
  console.log(`stop: ${await (await fetch(`${at}/stop`)).text()}`)
}
console.log(`ended with ${await ended}; reached the server: ${JSON.stringify(server.seen)}`)
if (process.env.FILE === undefined) console.log(`file: ${readFileSync(file, 'utf8')}`)
server.close()
rmSync(folder, { recursive: true, force: true })
