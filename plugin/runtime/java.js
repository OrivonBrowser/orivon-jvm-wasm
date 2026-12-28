// Starting Java in the page: the start of INTERFACES J3, which `java()` and the wrapped `child_process` both make. It is
// handed `spawn` (the shim's own) and the data the build wrote, so every bundle that holds it shares no state with another.
import { packedFile, prepares, prepareStep } from './site-files.js'
import { LaterChild } from './start-later.js'

/** Where the shim has the app's files (orivon-shim, VIRTUAL_ROOT): a file a program is given stands below it. */
export const APP_FILES = '/orivon/app'

/** What the start puts before the app's own arguments, which win. */
export const DEFAULTS = ['-XX:+UseSerialGC', '-Xmx512m', '-Xss1m', '-XX:-UsePerfData']

export const NOT_ALLOWED = 'Java was not started: this site was not allowed what it asks for. Answer the question to start it, or press the key beside the address to allow it.'

export const NOT_BUILT = 'orivon-jvm-wasm: this site was built without Java. Build it with "orivon-sdk build" (or start), with orivon-jvm-wasm in package.json'

/** `java`, `javaw`, or any path that ends in one of them below a `bin` folder. */
export const isJava = (command) => typeof command === 'string' && /^(?:javaw?|(?:.*\/)?bin\/javaw?)$/.test(command)

/** A path written in plain segments: `.` and `..` taken away. */
export const normalize = (path) => {
  const out = []
  for (const part of path.split('/')) {
    if (part === '..') out.pop()
    else if (part !== '' && part !== '.') out.push(part)
  }
  return `/${out.join('/')}`
}

const resolve = (base, path) => normalize(path.startsWith('/') ? path : `${base}/${path}`)

/** The arguments Java is given: two collectors end it, so one the app names takes the place of ours. */
export function argumentsOf (data, args) {
  const own = [...(data.vmArgs ?? []), ...args]
  const collector = own.some((arg) => /^-XX:\+Use\w*GC$/.test(arg))
  return [...DEFAULTS.filter((arg) => !(collector && arg === '-XX:+UseSerialGC')), ...own]
}

/** Each path an argument names: itself, and each part of a class path. */
const named = (args) => args.flatMap((arg) => (arg.startsWith('-') ? [] : arg.split(':')))

/**
 * The files of the site the program sees: the JDK at its own paths, and the app's jars at the path the app names them by,
 * which for a path relative to another folder than the app's own is a second entry of the same file.
 */
export function filesOf (data, cwd, args) {
  const files = new Map()
  const put = (path, file) => { if (!files.has(path)) files.set(path, { path, url: file.url, sha256: file.sha256, ...(file.gzip === true ? { gzip: true } : {}) }) }
  put(`${APP_FILES}${data.home}/bin/java`, data.program)
  for (const file of data.files) put(`${APP_FILES}${file.path}`, file)
  for (const one of [...data.jars, ...(data.read ?? [])]) put(`${data.appPath}/${one.path}`, one)
  for (const name of named(args)) {
    const wanted = normalize(name.startsWith('/') ? '/' : name).slice(1)
    const jar = name.startsWith('/') ? undefined : data.jars.find((one) => one.path === wanted)
    if (jar === undefined) continue
    const at = resolve(cwd, name)
    if (at.startsWith(`${APP_FILES}/`)) put(at, jar)
  }
  return [...files.values()]
}

/** The browser's first language as a locale name of this form: `it-IT` is `it_IT.UTF-8`. Undefined where it says none. */
export function localeOf (language) {
  const found = /^([a-z]{2,3})(?:-[A-Z][a-z]{3})?(?:-([A-Z]{2}))?(?:-|$)/.exec(language ?? '')
  return found === null ? undefined : `${found[1]}${found[2] === undefined ? '' : `_${found[2]}`}.UTF-8`
}

const currentFolder = () => {
  const cwd = globalThis.process?.cwd?.()
  return typeof cwd === 'string' && cwd.startsWith('/') ? cwd : APP_FILES
}

/** `stdio` as Node takes it, with descriptor 3 a pipe: the windows, or whatever the app's Java code writes there. */
function stdioOf (stdio) {
  const list = Array.isArray(stdio) ? stdio.slice(0, 3) : [stdio, stdio, stdio]
  return [list[0] ?? 'pipe', list[1] ?? 'pipe', list[2] ?? 'pipe', 'pipe']
}

/** What `spawn` is called with for one start of Java: `[command, args, options]`. */
export function startOf (data, args, options = {}, origin = globalThis.location?.origin, language = globalThis.navigator?.language) {
  const cwd = resolve(currentFolder(), String(options.cwd ?? currentFolder()))
  const given = options.env ?? globalThis.process?.env ?? {}
  const windows = options.windows !== undefined && options.windows !== false ? true : data.show === 'window'
  // Java takes its default locale from here, as a program on a desktop takes its user's. The app's own wins.
  const locale = given.LANG === undefined && given.LC_ALL === undefined ? localeOf(language) : undefined
  const env = {
    ...(locale === undefined ? {} : { LANG: locale }),
    HOME: APP_FILES,
    TMPDIR: `${APP_FILES}/tmp`,
    // The host would add to Java's loops a look for signals, which HotSpot does not need: it polls, and its signal
    // thread waits in a call. Without them a start is about a fifth shorter and loops run faster.
    ORIVON_PREEMPT: '0',
    ...Object.fromEntries(Object.entries(given).filter(([, value]) => value !== undefined)),
    JAVA_HOME: data.home,
    PWD: cwd,
    ...(windows ? { ORIVON_JVM_WINDOWS: '1' } : {})
  }
  const list = argumentsOf(data, args.map(String))
  const { windows: shown, shell, stdio, argv0, inPage, ...rest } = options
  const url = (file) => ({ ...file, url: new URL(file.url, origin).pathname })
  const files = filesOf(data, cwd, list)
  return [
    new URL(data.program.url, origin).pathname,
    list,
    {
      ...rest,
      argv0: argv0 ?? `${data.home}/bin/java`,
      cwd,
      env,
      stdio: stdioOf(stdio),
      inPage: { sha256: data.program.sha256, files: files.map(url) }
    }
  ]
}

/** A folder of `element`, or one over the whole page, for the windows of a program. */
function windowPlace (windows) {
  if (typeof windows === 'object' && windows !== null) return windows
  const element = document.createElement('div')
  element.style.cssText = 'position:fixed;inset:0;z-index:2147483000'
  document.body.append(element)
  return element
}

/**
 * Why a page that is not cross-origin isolated was not started, or undefined where this is not the reason: the site asks for
 * it and the person allowed nothing of what it asks. A site that does not ask is left to the shim, which says to ask.
 */
export async function notAllowed () {
  const app = globalThis.orivon?.app
  if (globalThis.crossOriginIsolated !== false || app === undefined) return undefined
  const [manifest, grants] = await Promise.all([app.manifest(), app.grants()]).catch(() => [])
  return manifest?.crossOriginIsolated === true && grants?.length === 0 ? NOT_ALLOWED : undefined
}

/**
 * `java(args, options)`: a `ChildProcess`. `show(stream, element)` draws the windows where `options.windows` or the
 * project's "show": "window" asks for them; the element is gone when Java ends. `fs` is the app's `fs.promises`.
 */
export function createJava (data, spawn, show, fs) {
  return function java (args = [], options = {}) {
    if (data === null || data === undefined) throw new Error(NOT_BUILT)
    const [command, list, asked] = startOf(data, args, options)
    const files = asked.inPage.files.map(packedFile)
    if (prepares(data)) files.push(prepareStep(data, fs))
    // A host that can have the program's own Worker read the files (inPage.ahead) spares the page a copy of them. A Worker
    // does not see what this page answers, so only where every file is one the site serves as it is.
    const answered = asked.inPage.files.some((file) => file.gzip === true) || prepares(data)
    const inPage = { ...asked.inPage, files, ...(answered ? {} : { ahead: true }) }
    const make = () => spawn(command, list, { ...asked, inPage })
    // Without isolation the start fails: a site that was refused says so, which only an answer of the browser can tell.
    const child = globalThis.crossOriginIsolated === false && globalThis.orivon?.app !== undefined
      ? new LaterChild(notAllowed().then((why) => { if (why !== undefined) throw new Error(why); return make }), [command, list, asked])
      : make()
    const windows = options.windows ?? (data.show === 'window' ? true : undefined)
    if (windows !== undefined && windows !== false && show !== undefined && typeof document !== 'undefined') {
      const place = windowPlace(windows)
      try {
        const shown = show(child.stdio[3], place, { single: windows === true })
        child.once('close', () => { shown?.close?.(); if (place !== windows) place.remove() })
      } catch (error) {
        console.error(`orivon-jvm-wasm: the windows cannot be shown: ${error.message}`)
        if (place !== windows) place.remove()
      }
    }
    return child
  }
}
