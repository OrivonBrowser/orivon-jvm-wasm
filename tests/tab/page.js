// The page of a tab that tests/tab/serve.mjs keeps: it starts Java as a site that ships it does (`spawn` with `inPage`, every file by
// its hash), gives it the files of one test, says what it prints while it runs, and gives back the files it left. Bundled against
// the shim by serve.mjs. `__tabSay` is serve.mjs's end.
import { spawn } from 'child_process'
import { promises as fs } from 'fs'
import { constants } from 'os'
import { showWindows } from '../../plugin/runtime/windows.js'

/** Where the shim has the site's files: a program sees what stands below it at `/`. */
const APP = '/orivon/app'
const PART = 3 << 18
const say = async (message) => { await globalThis.__tabSay(JSON.stringify(message)) }

/** Files the page was handed, by hash: each has one address for as long as the page lives, so the shim holds its bytes once. */
const held = new Map()
/** The files of a Java by the address of its program, the packed ones unpacked. */
const javas = new Map()
let input
let running

function picker () {
  input = document.createElement('input')
  input.type = 'file'
  input.multiple = true
  input.id = 'files'
  document.body.append(input)
}
if (document.body === null) addEventListener('DOMContentLoaded', picker); else picker()

/** Takes the files serve.mjs put in the picker, whose hashes are `hashes`, in that order. */
function take (hashes) {
  const files = [...input.files]
  if (files.length !== hashes.length) throw new Error(`${files.length} files came, and ${hashes.length} were sent`)
  hashes.forEach((sha256, at) => { held.set(sha256, { file: files[at], url: URL.createObjectURL(files[at]) }) })
  input.value = ''
}

async function javaOf (java) {
  let found = javas.get(java.program.url)
  if (found === undefined) {
    found = Promise.all(java.files.map(async (file) => {
      if (file.gzip !== true) return { path: `${APP}${file.path}`, url: file.url, sha256: file.sha256 }
      const answer = await fetch(file.url)
      if (!answer.ok || answer.body === null) throw new Error(`${file.url}: ${answer.status}`)
      const url = URL.createObjectURL(await new Response(answer.body.pipeThrough(new DecompressionStream('gzip'))).blob())
      return { path: `${APP}${file.path}`, url, sha256: file.sha256 }
    }))
    javas.set(java.program.url, found)
    found.catch(() => { javas.delete(java.program.url) })
  }
  return await found
}

const atMost = async (n, list, work) => {
  let next = 0
  await Promise.all(Array.from({ length: Math.min(n, list.length) }, async () => { while (next < list.length) await work(list[next++]) }))
}

/** The site's own folder as a new site has it: what the program before left is gone. */
async function clean () {
  for (const name of await fs.readdir(APP)) await fs.rm(`${APP}/${name}`, { recursive: true, force: true })
}

const folderOf = (path) => path.slice(0, path.lastIndexOf('/'))

/** Lays out what a test starts with. An entry with `site` is one the site ships: read-only, and given by its hash. */
async function layOut (entries) {
  await clean()
  // Each folder is made, those of shipped files too: the host lets no file be made in one that only shipped files make.
  const folders = new Set(entries.flatMap((entry) => entry.type === 'dir' ? [entry.path] : [folderOf(entry.path)]))
  for (const folder of [...folders].sort()) if (folder !== '') await fs.mkdir(`${APP}${folder}`, { recursive: true })
  await atMost(16, entries.filter((entry) => entry.type === 'file' && entry.site !== true), async ({ path, sha256, mode }) => {
    await fs.writeFile(`${APP}${path}`, new Uint8Array(await held.get(sha256).file.arrayBuffer()))
    if ((mode & 0o777) !== 0o644) await fs.chmod(`${APP}${path}`, mode & 0o777)
  })
  for (const { path, target } of entries.filter((entry) => entry.type === 'link')) await fs.symlink(target, `${APP}${path}`)
}

/** Every file, folder and link of the site's own folder, as `look` gives them. */
async function walk (folder, look) {
  for (const name of await fs.readdir(folder)) {
    const path = `${folder}/${name}`
    const about = await fs.lstat(path).catch(() => undefined)
    if (about === undefined) continue
    await look(path, about)
    if (about.isDirectory()) await walk(path, look)
  }
}
const stampOf = (about) => `${about.size} ${about.mtimeMs} ${about.mode & 0o777}`

/** Where windows are shown: as large as the screen that desktop Java has in tests/awt. */
function screen () {
  document.getElementById('screen')?.remove()
  const place = document.createElement('div')
  place.id = 'screen'
  place.style.cssText = 'position: fixed; left: 0; top: 0; width: 1000px; height: 700px; background: #808080'
  document.body.append(place)
  return place
}

/** Runs one program: `{ id, java, entries, args, argv0, cwd, env }`. Says `began`, `out` and `end`, and answers once the last is said. */
async function run ({ id, java, entries, args, cwd, env }) {
  const files = await javaOf(java)
  await layOut(entries)
  const before = new Map()
  await walk(APP, (path, about) => { before.set(path, about.isDirectory() ? 'dir' : stampOf(about)) })
  const home = java.home
  const site = entries.filter((entry) => entry.site === true).map(({ path, sha256 }) => ({ path: `${APP}${path}`, url: held.get(sha256).url, sha256 }))
  const began = performance.now()
  const child = spawn(java.program.url, args, {
    argv0: `${home}/bin/java`,
    cwd: `${APP}${cwd === '/' ? '' : cwd}`,
    env,
    stdio: ['pipe', 'pipe', 'pipe', 'pipe'],
    inPage: { path: `${home}/bin/java`, sha256: java.program.sha256, files: [{ path: `${APP}${home}/bin/java`, ...java.program }, ...files, ...site] }
  })
  running = { id, child, before }
  child.stdin.on('error', () => {})
  child.stdio[3]?.on('error', () => {})
  // A program with windows shows them in the page; tests/awt/run.mjs and tests/gui are who uses them, at one pixel for one unless TAB_SCALE is "page".
  const windows = env.ORIVON_JVM_WINDOWS === '1' ? showWindows(child.stdio[3], screen(), env.TAB_SCALE === 'page' ? {} : { scale: 1 }) : undefined
  let first
  // Input is asked for now: what came sooner would be for nobody.
  let said = say({ id, ready: true })
  for (const [fd, stream] of [[1, child.stdout], [2, child.stderr]]) {
    stream.on('data', (data) => {
      first ??= performance.now() - began
      // One after another, so that serve.mjs has them as they came, and the program waits where nobody takes them.
      stream.pause()
      said = said.then(async () => { await say({ id, out: fd, data: data.toString('base64') }) }).finally(() => { stream.resume() })
    })
  }
  const end = await new Promise((resolve) => {
    child.on('error', (error) => { resolve({ error: error.message }) })
    child.on('close', (code, signal) => { resolve({ code, signal, number: signal === null ? null : constants.signals[signal] ?? 0 }) })
  })
  windows?.close()
  await said
  const ms = performance.now() - began
  return { ...end, ms, first: first ?? null, bytes: performance.memory?.usedJSHeapSize ?? null }
}

/** What the program left: each new or changed file, folder and link, and the paths that are gone. */
async function gather (id, most) {
  const { before } = running
  const seen = new Set()
  await walk(APP, async (path, about) => {
    seen.add(path)
    const at = path.slice(APP.length)
    if (about.isDirectory()) {
      if (!before.has(path)) await say({ id, left: 'dir', path: at, mode: about.mode & 0o777 })
    } else if (about.isSymbolicLink()) await say({ id, left: 'link', path: at, target: await fs.readlink(path) })
    else if (about.isFile() && before.get(path) !== stampOf(about)) {
      if (about.size > most) { await say({ id, left: 'large', path: at, size: about.size }); return }
      const handle = await fs.open(path, 'r').catch(async (error) => { await say({ id, left: 'unread', path: at, why: error.message }) })
      if (handle === undefined) return
      try {
        const part = Buffer.allocUnsafe(PART)
        let offset = 0
        for (;;) {
          const { bytesRead } = await handle.read(part, 0, PART, offset)
          if (bytesRead === 0 && offset > 0) break
          await say({ id, left: 'file', path: at, offset, mode: about.mode & 0o777, mtime: about.mtimeMs, data: part.subarray(0, bytesRead).toString('base64') })
          offset += bytesRead
          if (bytesRead === 0) break
        }
      } finally { await handle.close() }
    }
  })
  await say({ id, gone: [...before.keys()].filter((path) => !seen.has(path)).map((path) => path.slice(APP.length)) })
}

globalThis.tabJava = {
  missing: (hashes) => hashes.filter((sha256) => !held.has(sha256)),
  take,
  warm: async (java) => { await javaOf(java) },
  run,
  gather,
  input: (id, data) => {
    if (running?.id !== id) return
    if (data === null) running.child.stdin.end(); else running.child.stdin.write(Buffer.from(data, 'base64'))
  },
  kill: (id, signal) => running?.id === id && running.child.kill(signal)
}
