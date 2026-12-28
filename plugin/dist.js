// @ts-check
// What the build of Java gives (INTERFACES J3), from the package's own `dist/` or the folder `ORIVON_JVM_DIST` names:
// each file read and held to its SHA-256, so a site is never built from bytes that are not the ones listed.
import { createHash } from 'node:crypto'
import { existsSync, readFileSync, statSync } from 'node:fs'
import { basename, isAbsolute, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { gunzipSync } from 'node:zlib'
import { problem, warning } from './findings.js'

export const DIST_ENV = 'ORIVON_JVM_DIST'
const HERE = fileURLToPath(new URL('.', import.meta.url))
/** The package's `dist/`; in the repository, where the plugin is a folder of its own, the one beside it. */
const OWN = basename(HERE) === 'plugin' ? join(HERE, '../dist') : join(HERE, 'dist')
const HEX = /^[0-9a-f]{64}$/
const WASM = Buffer.from([0, 97, 115, 109])

export const sha256 = (bytes) => createHash('sha256').update(bytes).digest('hex')

/** A relative address inside the folder, written with `/`. */
const safe = (url) => typeof url === 'string' && url !== '' && !isAbsolute(url) && !url.includes('\\') && url.split('/').every((part) => part !== '' && part !== '.' && part !== '..')

/**
 * @returns {{ dist?: { dir: string, version: string, home: string, program: any, files: any[], copies: Map<string, string>, notices?: string }, findings: object[] }}
 */
export function readDist (env) {
  const named = env[DIST_ENV]
  const dir = named === undefined || named === '' ? OWN : resolve(named)
  const at = join(dir, 'jdk.json')
  let listed
  try {
    listed = JSON.parse(readFileSync(at, 'utf8'))
  } catch (error) {
    const own = dir === OWN ? `this package holds no Java: ${DIST_ENV} names the folder of one that is built` : `no Java there: ${error.message}`
    return { findings: [problem(at, own)] }
  }
  const findings = []
  const copies = new Map()
  const take = (entry, what) => {
    if (!safe(entry?.url) || !HEX.test(entry?.sha256 ?? '')) { findings.push(problem(at, `${what} needs "url" (a path in the folder) and "sha256"`)); return undefined }
    const file = join(dir, entry.url)
    let bytes
    try {
      bytes = readFileSync(file)
    } catch (error) {
      findings.push(problem(file, `listed in jdk.json and not there: ${error.message}`))
      return undefined
    }
    if (entry.gzip === true) {
      try {
        bytes = gunzipSync(bytes)
      } catch (error) {
        findings.push(problem(file, `listed as packed ("gzip") and cannot be unpacked: ${error.message}`))
        return undefined
      }
    }
    if (sha256(bytes) !== entry.sha256) { findings.push(problem(file, `its SHA-256 is not the one jdk.json lists`)); return undefined }
    copies.set(entry.url, file)
    return bytes
  }
  const home = listed.home
  if (typeof home !== 'string' || !home.startsWith('/') || typeof listed.version !== 'string' || !Array.isArray(listed.files)) {
    return { findings: [problem(at, 'jdk.json needs "version", "home" (an absolute path), "program" and "files"')] }
  }
  // The page starts the program by its address in the site, and a packed one has none.
  if (listed.program?.gzip === true) findings.push(problem(at, 'the program is packed ("gzip"), and only the files Java reads may be'))
  const program = take(listed.program, 'program')
  if (program !== undefined && !program.subarray(0, 4).equals(WASM)) findings.push(problem(listed.program.url, 'the program is no WebAssembly module'))
  const files = []
  for (const [index, entry] of listed.files.entries()) {
    if (typeof entry?.path !== 'string' || !entry.path.startsWith(`${home}/`)) { findings.push(problem(at, `files[${String(index)}] needs "path" below ${home}`)); continue }
    if (take(entry, `files[${String(index)}]`) !== undefined) files.push({ path: entry.path, url: entry.url, sha256: entry.sha256, ...(entry.gzip === true ? { gzip: true } : {}) })
  }
  const helper = join(dir, 'jspawnhelper.wasm')
  const helperPath = `${home}/lib/jspawnhelper`
  if (!files.some((file) => file.path === helperPath)) {
    if (existsSync(helper) && statSync(helper).isFile()) {
      const hash = sha256(readFileSync(helper))
      copies.set('jspawnhelper.wasm', helper)
      files.push({ path: helperPath, url: 'jspawnhelper.wasm', sha256: hash })
    } else {
      findings.push(warning(helper, 'there is no jspawnhelper: a Java program that starts another cannot'))
    }
  }
  // What the site gives out is under the GPL, which asks for these to go with it.
  const notices = join(dir, 'THIRD-PARTY-NOTICES')
  const source = join(dir, 'SOURCE.txt')
  for (const [file, what] of [[notices, 'the licence texts and notices'], [source, 'where the source of the program is']]) {
    if (!existsSync(file) || statSync(file).size === 0) findings.push(problem(file, `it is not there, and a site that ships Java carries ${what}`))
  }
  // A second program that loads libraries, for a site that lists its own (nativeLibraries).
  let pic
  if (listed.pic !== undefined) {
    const bytes = take(listed.pic, 'pic')
    if (bytes !== undefined && !bytes.subarray(0, 4).equals(WASM)) findings.push(problem(listed.pic.url, 'the program is no WebAssembly module'))
    else if (bytes !== undefined) pic = { url: listed.pic.url, sha256: listed.pic.sha256 }
  }
  if (findings.some((one) => one.level === 'problem')) return { findings }
  return {
    findings,
    dist: { dir, version: listed.version, home, program: { url: listed.program.url, sha256: listed.program.sha256 }, ...(pic === undefined ? {} : { pic }), files, copies, notices, source }
  }
}
