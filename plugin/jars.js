// @ts-check
// The jars a site ships: those the settings name, those the code names, those a jar's own `Class-Path` names, and a check
// of each for what cannot work here.
import { existsSync, lstatSync, readdirSync, readFileSync, realpathSync, statSync } from 'node:fs'
import { basename, dirname, isAbsolute, join, relative, resolve, sep } from 'node:path'
import { hint, problem, warning } from './findings.js'
import { walkJar } from './zip.js'

/** The newest class file Java 27 reads: 44 plus the release. */
export const NEWEST_CLASS = 71
const NATIVE = /\.(?:so(?:\.\d+)*|dll|dylib|jnilib)$/i
const SKIPPED = new Set(['node_modules', 'dist'])

const posix = (path) => path.split(sep).join('/')
const isFile = (path) => existsSync(path) && statSync(path).isFile()

/** Every jar below a folder, or every file for the ending `''`, but for what is hidden. */
function below (dir, ending = '.jar') {
  return readdirSync(dir, { withFileTypes: true }).filter((entry) => !entry.name.startsWith('.') && !SKIPPED.has(entry.name)).flatMap((entry) => {
    const path = join(dir, entry.name)
    return entry.isDirectory() ? below(path, ending) : (entry.name.endsWith(ending) ? [path] : [])
  })
}

/** The name by which Java looks for a library of its own build: from the last `lib` of the file's name, without its ending. */
export const libraryName = (name) => /(?:^|.*?[^a-z])?(lib[^/]*?)\.(?:so(?:\.\d+)*|dll|dylib|jnilib)$/i.exec(basename(name))?.[1]
/** A Windows library has no `lib`: `sqlitejdbc.dll` is the `libsqlitejdbc.so` of the same program. */
const stem = (name) => basename(name).replace(/\.(?:so(?:\.\d+)*|dll|dylib|jnilib)$/i, '').replace(/^.*?lib(?=.)/i, '')

/** The strings of the code that end in `.jar`, each with the file and line that holds it. */
export function namedInCode (sources) {
  const found = []
  for (const source of sources) {
    for (const [index, line] of source.text.split('\n').entries()) {
      for (const match of line.matchAll(/(['"`])([^'"`\n$*?]*\.jar)\1/g)) found.push({ name: match[2], file: source.path, line: index + 1 })
      // The jars of a class path written as one string.
      for (const match of line.matchAll(/(['"`])([^'"`\n$*?\s]*\.jar(?::[^'"`\n$*?\s]*\.jar)+)\1/g)) for (const name of match[2].split(':')) found.push({ name, file: source.path, line: index + 1 })
    }
  }
  return found
}

/** `Class-Path` of a manifest: its lines of 72 bytes joined, its entries, relative to the jar's folder. */
export function classPathOf (manifest) {
  const main = manifest.replace(/\r\n?/g, '\n').replace(/\n /g, '').split('\n\n')[0]
  const line = main.split('\n').find((one) => /^class-path:/i.test(one))
  return line === undefined ? [] : line.slice(line.indexOf(':') + 1).trim().split(/\s+/).filter(Boolean)
}

/** `Main-Class` of a manifest, or '': without one, `java -jar` cannot start the jar. */
export function mainClassOf (manifest) {
  const main = manifest.replace(/\r\n?/g, '\n').replace(/\n /g, '').split('\n\n')[0]
  const line = main.split('\n').find((one) => /^main-class:/i.test(one))
  return line === undefined ? '' : line.slice(line.indexOf(':') + 1).trim()
}

/**
 * What one jar holds that matters: its class path, its native libraries, and the newest class file. Classes below
 * `META-INF/versions/` are read by the Java of their number alone and are left out.
 */
export function inspect (path) {
  const natives = []
  let newest = 0
  let newestClass = ''
  let classPath = []
  let mainClass = ''
  walkJar(path, (entry, read, depth) => {
    if (NATIVE.test(entry)) natives.push(entry)
    else if (depth === 0 && entry === 'META-INF/MANIFEST.MF') {
      const manifest = read().toString('utf8')
      classPath = classPathOf(manifest)
      mainClass = mainClassOf(manifest)
    } else if (entry.endsWith('.class') && !entry.startsWith('META-INF/')) {
      const head = read(8)
      if (head.length === 8 && head.readUInt32BE(0) === 0xcafebabe && head.readUInt16BE(6) > newest) {
        newest = head.readUInt16BE(6)
        newestClass = entry
      }
    }
  })
  return { natives, newest, newestClass, classPath, mainClass }
}

const under = (dir, path) => {
  const rel = relative(dir, path)
  return rel === '' || rel === '..' || rel.startsWith(`..${sep}`) || isAbsolute(rel) ? undefined : posix(rel)
}

/** The path below the project, or undefined where the file is outside it, a link on the way to it included. */
const inside = (dir, path) => (existsSync(path) && under(realpathSync(dir), realpathSync(path)) === undefined ? undefined : under(dir, path))

/** Whether a path that is there leads out of the project, which is then not looked through. */
const leaves = (dir, path) => {
  const rel = relative(realpathSync(dir), realpathSync(path))
  return rel === '..' || rel.startsWith(`..${sep}`) || isAbsolute(rel)
}

/** The jars asked for, before their class paths are followed. */
function asked (dir, settings, sources) {
  const found = []
  const findings = []
  for (const name of [...(settings.jar === undefined ? [] : [settings.jar]), ...(settings.jars ?? [])]) {
    const path = resolve(dir, name)
    if (!existsSync(path)) findings.push(problem('package.json', `"orivon-jvm" names ${name}, which is not there`))
    else if (statSync(path).isDirectory()) {
      if (leaves(dir, path)) findings.push(problem('package.json', `"orivon-jvm" names the folder ${name}, which is outside the project, or a link leads out of it to it: a site ships only what the project holds`))
      else found.push(...below(path))
    }
    else found.push(path)
  }
  for (const { name, file, line } of namedInCode(sources)) {
    const path = [resolve(dir, dirname(file), name), resolve(dir, name)].find(isFile)
    if (path !== undefined) found.push(path)
    else if (!isAbsolute(name)) findings.push(hint(`${file}:${String(line)}`, `${name} is named here and no file of the project: a jar the program needs must be in the project (or named in "orivon-jvm".jars)`))
  }
  if (found.length === 0 && findings.every((one) => one.level !== 'problem')) {
    const roots = readdirSync(dir).filter((name) => name.endsWith('.jar') && !name.startsWith('.'))
    found.push(...roots.map((name) => join(dir, name)))
  }
  return { found, findings }
}

/**
 * The jars to ship, each with its path from the project, and what is wrong with them.
 * @returns {{ jars: Array<{ path: string, file: string }>, findings: object[] }}
 */
export function findJars (dir, settings, sources) {
  const { found, findings } = asked(dir, settings, sources)
  const own = new Set((Array.isArray(settings.nativeLibraries) ? settings.nativeLibraries : []).map(stem))
  const jars = new Map()
  const queue = [...found]
  const absent = new Map()
  while (queue.length > 0) {
    const file = queue.shift()
    const path = inside(dir, file)
    if (path === undefined) {
      findings.push(problem(file, 'this jar is outside the project, or a link leads out of it to it: a site ships only what the project holds'))
      continue
    }
    if (jars.has(path)) continue
    jars.set(path, file)
    let facts
    try {
      facts = inspect(file)
    } catch (error) {
      findings.push(problem(path, `this jar cannot be read: ${error.message}`))
      continue
    }
    if (facts.newest > NEWEST_CLASS) {
      findings.push(problem(path, `${facts.newestClass} was compiled for Java ${String(facts.newest - 44)}, and this site runs Java 27: compile it for 27 or an older release`))
    }
    // A library the site ships its own build of is not a fault: Java finds that one by the same name.
    const natives = facts.natives.filter((name) => !own.has(stem(name)))
    if (natives.length > 0) {
      const names = `${natives.slice(0, 6).join(', ')}${natives.length > 6 ? ` and ${String(natives.length - 6)} more` : ''}`
      const why = `this jar holds native libraries (${names}), built for a processor: Java in a page cannot load them`
      const wanted = [...new Set(natives.map((name) => libraryName(name) ?? `lib${stem(name)}`))].map((name) => `${name}.so`)
      const build = `Build ${wanted.join(', ')} from its sources for Java here (scripts/jni-lib.sh of orivon-jvm-wasm, in the package below source/, where notes/jni.md says how) and list the file in "orivon-jvm".nativeLibraries`
      findings.push(settings.nativeLibraries === 'optional'
        ? warning(path, `${why}, and the program runs only where it does without them`)
        : problem(path, `${why}. ${build}; where the program does without them, write "nativeLibraries": "optional" instead`))
    }
    for (const entry of facts.classPath) {
      let target
      try {
        target = resolve(dirname(file), decodeURIComponent(entry))
      } catch {
        continue
      }
      if (isFile(target) && target.endsWith('.jar')) queue.push(target)
      else if (!existsSync(target)) absent.set(path, [...(absent.get(path) ?? []), entry])
    }
  }
  for (const [path, entries] of absent) {
    const more = entries.length > 3 ? ` and ${String(entries.length - 3)} more` : ''
    findings.push(hint(path, `its Class-Path names ${entries.slice(0, 3).join(', ')}${more}, which ${entries.length > 1 ? 'are' : 'is'} not there: Java passes over ${entries.length > 1 ? 'them' : 'it'}`))
  }
  if (jars.size === 0 && settings.show !== undefined) findings.push(problem('package.json', '"orivon-jvm" shows a program and there is no jar: write "jar": "app.jar"'))
  return { jars: [...jars].map(([path, file]) => ({ path, file })), findings }
}

/** A site's file holds this much at most (Orivon's limit, and the SDK's). */
const LARGEST_FILE = 64 * 1024 * 1024

/**
 * The files the settings name for the program to read, each file of a named folder among them, but for the jars that ship
 * already: `read` ones are there read-only, `writable` ones are copied to the site's own files.
 * @returns {{ read: Array<{ path: string, file: string }>, writable: Array<{ path: string, file: string }>, findings: object[] }}
 */
export function findFiles (dir, settings, jars) {
  const findings = []
  const found = new Map()
  const shipped = new Set(jars.map((jar) => jar.path))
  for (const entry of settings.files ?? []) {
    const { path: name, writable = false } = typeof entry === 'string' ? { path: entry } : entry
    const named = resolve(dir, name)
    if (!existsSync(named)) { findings.push(problem('package.json', `"orivon-jvm".files names ${name}, which is not there`)); continue }
    if (statSync(named).isDirectory() && leaves(dir, named)) { findings.push(problem('package.json', `"orivon-jvm".files names the folder ${name}, which is outside the project, or a link leads out of it to it: a site ships only what the project holds`)); continue }
    for (const file of statSync(named).isDirectory() ? below(named, '') : [named]) {
      const path = inside(dir, file)
      if (path === undefined) findings.push(problem(file, 'this file is outside the project, or a link leads out of it to it: a site ships only what the project holds'))
      else if (lstatSync(file).isSymbolicLink()) findings.push(problem(path, 'this is a link: a site ships files, so put the file itself there'))
      else if (statSync(file).size > LARGEST_FILE) findings.push(problem(path, `this file is over ${String(LARGEST_FILE / (1024 * 1024))} MiB, which is all a file of a site may hold`))
      // Named writable once is writable, however often it is named.
      else if (!shipped.has(path)) found.set(path, { path, file, writable: writable || found.get(path)?.writable === true })
    }
  }
  const all = [...found.values()]
  const pick = (writable) => all.filter((one) => one.writable === writable).map(({ path, file }) => ({ path, file }))
  return { read: pick(false), writable: pick(true), findings }
}

/**
 * The libraries of the site's own that "nativeLibraries" lists, each shipped at /usr/lib by its name.
 * @returns {{ libraries: Array<{ name: string, file: string }>, findings: object[] }}
 */
export function findLibraries (dir, settings) {
  const findings = []
  const libraries = new Map()
  for (const named of Array.isArray(settings.nativeLibraries) ? settings.nativeLibraries : []) {
    const file = resolve(dir, named)
    const path = inside(dir, file)
    const name = basename(file)
    const say = (what) => findings.push(problem('package.json', `"orivon-jvm".nativeLibraries names ${named}, ${what}`))
    if (!isFile(file)) say('which is not there')
    else if (path === undefined) say('which is outside the project, or a link leads out of it to it: a site ships only what the project holds')
    else if (!/^lib.+\.so$/.test(name)) say('and Java looks for a library by the name lib<name>.so')
    else if (libraries.has(name)) say(`and another library is called ${name}`)
    else if (!readFileSync(file).subarray(0, 4).equals(Buffer.from([0, 97, 115, 109]))) say('which is a library of a computer (Linux, Windows or macOS), not one built for this Java: build it with scripts/jni-lib.sh')
    else libraries.set(name, { name, file })
  }
  return { libraries: [...libraries.values()], findings }
}
