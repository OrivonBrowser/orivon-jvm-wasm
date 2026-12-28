// @ts-check
// What a site ships of Java: the image with only the modules its jars need, and none of the files only the others read.
// The browser takes no file over 64 MiB, so the whole runtime cannot ship.
import { mkdirSync, writeFileSync } from 'node:fs'
import { gzipSync } from 'node:zlib'
import { join } from 'node:path'
import { sha256 } from './dist.js'
import { hint, problem } from './findings.js'
import { modulesOf, readImage, subsetImage } from './image.js'
import { neededModules } from './needed.js'
import { imageOf } from './checks.js'

export const LARGEST_FILE = 64 * 1024 * 1024
/** As `scripts/dist.sh` packs what is large. */
const PACK_OVER = 48 * 1024 * 1024

const mb = (bytes) => `${(bytes / 1e6).toFixed(1)} MB`

/** Files of the JDK only some module reads, by the start of their path below the home. */
const OF_MODULE = [['lib/ct.sym', 'jdk.compiler'], ['lib/jfr/', 'jdk.jfr'], ['lib/jexec', '']]

/**
 * `dist` cut down to what `jars` need (`settings.modules` adds): the files to list and to copy.
 * @returns {{ files: any[], copies: Map<string, string>, findings: object[] }}
 */
export function slim (dist, jars, settings, scratch) {
  const image = imageOf(dist)
  const copies = new Map(dist.copies)
  if (image === undefined) return { files: dist.files, copies, findings: [] }
  const at = `${dist.home}/lib/modules`
  const { modules } = neededModules(image, jars.map((jar) => jar.file), settings.modules ?? [])
  const small = subsetImage(image, modules)
  // A file a site may hold is packed where it is large, as the whole image is (INTERFACES J3).
  const packed = small.length > PACK_OVER
  const bytes = packed ? gzipSync(small, { level: 9 }) : small
  mkdirSync(scratch, { recursive: true })
  const made = join(scratch, packed ? 'modules.gz' : 'modules')
  writeFileSync(made, bytes)
  const files = dist.files.filter((file) => {
    const inHome = file.path.slice(dist.home.length + 1)
    const only = OF_MODULE.find(([path]) => inHome.startsWith(path))
    const keep = only === undefined || (only[1] !== '' && modules.includes(only[1]))
    if (!keep) copies.delete(file.url)
    return keep
  }).map((file) => {
    if (file.path !== at) return file
    copies.delete(file.url)
    const url = `${file.url.replace(/\.gz$/, '')}${packed ? '.gz' : ''}`
    copies.set(url, made)
    const { gzip, ...plain } = file
    return { ...plain, url, sha256: sha256(small), ...(packed ? { gzip: true } : {}) }
  })
  const findings = []
  const more = modulesOf(readImage(image)).includes('jdk.localedata') && !modules.includes('jdk.localedata')
    ? '; formats of languages other than English need "jdk.localedata" (30 MB more)'
    : ''
  findings.push(hint('package.json', `Java keeps ${String(modules.length)} of its modules (${modules.join(', ')}): ${mb(small.length)} of ${mb(image.length)}. What the program loads by a name it builds is added by "orivon-jvm".modules${more}`))
  if (bytes.length > LARGEST_FILE) {
    findings.push(problem('package.json', `the Java this program needs is ${mb(bytes.length)} packed, more than the ${mb(LARGEST_FILE)} the browser takes in one file: leave a module out of "orivon-jvm".modules, or ship a jar that needs less`))
  }
  return { files, copies, findings }
}
