// The files of a start that are not the site's bytes as they are. The shim reads each file of `inPage.files` with `fetch`,
// so the page answers two kinds of address itself: a packed file ("gzip": true, INTERFACES J3), unpacked as it arrives,
// and the step that readies the app's own files. A start so stays the shim's own ChildProcess, which has its
// `pid` at once and runs only when every file is there.

/** The answers, by address, shared by every bundle of the page: only one of them may wrap `fetch`. */
const KEY = Symbol.for('orivon.jvm.answers')
/** SHA-256 of no bytes: what the copying step answers once it is done. */
const EMPTY = 'e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855'

function answers () {
  let held = globalThis[KEY]
  if (held === undefined) {
    held = globalThis[KEY] = { map: new Map(), real: globalThis.fetch }
    const { map, real } = held
    globalThis.fetch = (input, init) => (typeof input === 'string' && map.has(input) ? map.get(input)() : real.call(globalThis, input, init))
  }
  return held
}

const origin = () => globalThis.location?.origin ?? 'http://localhost'
const pathOf = (url) => new URL(url, origin()).pathname

async function get (url) {
  const answer = await answers().real.call(globalThis, new URL(url, origin()).href)
  return answer
}

async function unpacked (url) {
  const answer = await get(url)
  if (!answer.ok || answer.body === null) return answer
  // A stream that stops part way and one that is not gzip fail with the same few words, whatever the browser had for them.
  try {
    return new Response(await new Response(answer.body.pipeThrough(new DecompressionStream('gzip'))).blob())
  } catch (error) {
    throw new Error(`it could not be unpacked, so it is damaged or did not arrive whole: ${error.message}`)
  }
}

/** A packed file as a start names it: at an address the page answers with the unpacked bytes. */
export function packedFile (file) {
  if (file.gzip !== true) return { path: file.path, url: pathOf(file.url), sha256: file.sha256 }
  const url = `${pathOf(file.url)}?orivon-unpacked`
  answers().map.set(new URL(url, origin()).href, () => unpacked(pathOf(file.url)))
  return { path: file.path, url, sha256: file.sha256 }
}

const hex = async (bytes) => [...new Uint8Array(await crypto.subtle.digest('SHA-256', bytes))].map((byte) => byte.toString(16).padStart(2, '0')).join('')

const exists = async (fs, path) => await fs.access(path).then(() => true, () => false)

/**
 * Copies each writable file to the site's own files, where the program may change it. A file is copied once: the list of
 * those done is kept, so one the program removed stays removed, and one it changed is never written over.
 */
export async function copyWritable (fs, appPath, files) {
  // Two tabs that open together would each copy, and the later one over what the first's program has changed by then.
  const { locks } = globalThis.navigator ?? {}
  await (locks === undefined ? copyAll(fs, appPath, files) : locks.request(`orivon-jvm-wasm writable ${appPath}`, async () => { await copyAll(fs, appPath, files) }))
}

async function copyAll (fs, appPath, files) {
  const state = `${appPath}/.orivon-jvm`
  const list = `${state}/copied.json`
  const known = await fs.readFile(list, 'utf8').then(JSON.parse).catch(() => [])
  const done = new Set(Array.isArray(known) ? known : [])
  const folder = async (path) => { await fs.mkdir(path.slice(0, path.lastIndexOf('/')), { recursive: true }) }
  for (const file of files) {
    if (done.has(file.path)) continue
    const target = `${appPath}/${file.path}`
    if (!(await exists(fs, target))) {
      const answer = await get(file.url)
      if (!answer.ok) throw new Error(`${file.path} could not be read: the site answered ${String(answer.status)}`)
      const bytes = new Uint8Array(await answer.arrayBuffer())
      if (await hex(bytes) !== file.sha256) throw new Error(`${file.path} is not the file the build listed: its SHA-256 differs`)
      await folder(target)
      // Written aside and renamed: a page closed half way through leaves no half file the next start takes for done.
      await fs.writeFile(`${target}.orivon-new`, bytes)
      await fs.rename(`${target}.orivon-new`, target)
    }
    done.add(file.path)
    await folder(list)
    await fs.writeFile(list, JSON.stringify([...done]))
  }
}

/** The folders, from the app's own, that hold a file the site ships beside the program. */
const foldersOf = (data) => [...new Set([...(data.jars ?? []), ...(data.read ?? []), ...(data.writable ?? [])]
  .flatMap(({ path }) => (path.includes('/') ? [path.slice(0, path.lastIndexOf('/'))] : [])))]

/** Whether a start of this site has anything to do to the app's own files before the program runs. */
export const prepares = (data) => data.writable !== undefined || foldersOf(data).length > 0

/**
 * The entry of `inPage.files` whose reading readies the app's own files, before the program runs. Each folder of a shipped
 * file is made there too: the host shows one that only shipped files make and lets no new file be created in it
 * (notes/host-faults/served-folder-create.c). The writable files are then copied.
 */
export function prepareStep (data, fs) {
  const url = `${pathOf(data.program.url)}?orivon-prepare`
  answers().map.set(new URL(url, origin()).href, async () => {
    // Where the files are not granted the program starts all the same, and its own calls say so.
    await Promise.all(foldersOf(data).map(async (folder) => { await fs.mkdir(`${data.appPath}/${folder}`, { recursive: true }).catch(() => {}) }))
    try {
      if (data.writable !== undefined) await copyWritable(fs, data.appPath, data.writable)
    } catch (error) {
      throw new Error(`the program's writable files could not be copied: ${error.message}`)
    }
    return new Response('')
  })
  return { path: `${data.appPath}/.orivon-jvm/files`, url, sha256: EMPTY }
}
