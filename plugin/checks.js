// @ts-check
// What would fail only in the tab, said by `check`, `start` and `build`: a jar with no Main-Class, classes it needs and no
// jar holds, windows this Java cannot draw, a socket the site asks no permission for.
import { readFileSync } from 'node:fs'
import { gunzipSync } from 'node:zlib'
import { problem, warning } from './findings.js'
import { inspect } from './jars.js'
import { neededModules, unheld, usesOf } from './needed.js'

const SHOWN = 4

/** The jar `java -jar` runs: the one named, or the only one. */
export const mainJar = (jars, settings) => {
  const named = settings.jar?.replace(/^\.\//, '')
  return named === undefined ? (jars.length === 1 ? jars[0] : undefined) : jars.find((jar) => jar.path === named)
}

const netOf = (settings) => settings.net ?? {}

/**
 * `image`: the bytes of this Java's `lib/modules`, or undefined where no Java is there to judge by. Jars that cannot be
 * read are findings of `findJars` already, so they are left out here.
 */
export function checkProgram (jars, settings, image) {
  const findings = []
  const files = []
  for (const jar of jars) {
    try { inspect(jar.file); files.push(jar.file) } catch {}
  }
  if (files.length === 0) return findings
  const run = mainJar(jars, settings)
  // The page of a project with no code runs `java -jar`: it needs one jar and a Main-Class in it.
  if (settings.show !== undefined) {
    if (run === undefined) findings.push(problem('package.json', `"orivon-jvm" says what to show and not which jar: write "jar": "${jars[0].path}" (there are ${String(jars.length)})`))
    else if (files.includes(run.file) && inspect(run.file).mainClass === '') {
      findings.push(problem(run.path, 'its manifest names no Main-Class, so "java -jar" cannot start it: build the jar with one (jar --main-class app.Main, or Main-Class in the manifest)'))
    }
  }
  const uses = usesOf(files)
  const tcp = netOf(settings).tcp ?? {}
  const page = settings.show !== undefined && settings.show !== 'console' && settings.show !== 'window'
  if (uses.connects && tcp.connect === undefined && netOf(settings).udp === undefined && netOf(settings).https === undefined) {
    findings.push(warning('package.json', 'the jar holds code that opens network connections and "orivon-jvm".net asks for none, so those fail in the tab: write "net": { "tcp": { "connect": ["*:443"] } } (the ports it dials), unless the program only talks to itself'))
  }
  if (uses.listens && !page && tcp.listen === undefined) {
    findings.push(warning('package.json', 'the jar holds code that listens on a port and "orivon-jvm".net asks for none, so that fails in the tab: write "net": { "tcp": { "listen": { "local": ["8080"] } } } for its port, unless the program never does'))
  }
  if (image === undefined) return findings
  const { missing } = neededModules(image, files, settings.modules ?? [])
  for (const [module, packages] of missing) {
    if (packages.length === 0) findings.push(problem('package.json', `"orivon-jvm".modules names ${module}, which this Java does not have`))
    else {
      const what = `the jars use ${module} (${packages.slice(0, SHOWN).join(', ')}), which this Java does not have`
      // Films and web pages are parts of a window; without the rest of JavaFX there is none.
      const whole = settings.show === 'window' && !packages.every((name) => /^javafx\.scene\.(?:media|web)(?:\.|$)/.test(name))
      findings.push(whole ? problem('package.json', `${what}, so no window can be drawn`) : warning('package.json', `${what}: the program fails where it reaches them`))
    }
  }
  const lost = unheld(image, files)
  if (lost.length > 0) {
    const more = lost.length > SHOWN ? ` and ${String(lost.length - SHOWN)} more` : ''
    findings.push(warning(run?.path ?? 'package.json', `the jars use classes no jar holds (${lost.slice(0, SHOWN).join(', ')}${more}): if the program needs them, ship their jars in "orivon-jvm".jars or build one jar with its dependencies (maven-shade-plugin, gradle shadowJar)`))
  }
  return findings
}

/** The `lib/modules` of a folder of Java, or undefined. */
export function imageOf (dist) {
  const file = dist?.copies.get(dist.files.find((one) => one.path === `${dist.home}/lib/modules`)?.url ?? '')
  return file === undefined ? undefined : readImageFile(file)
}

/** The bytes of `file` where they are a runtime image; a stand-in of a test is not. A large one is shipped packed (J3). */
function readImageFile (file) {
  let bytes = readFileSync(file)
  if (bytes[0] === 0x1f && bytes[1] === 0x8b) bytes = gunzipSync(bytes)
  return bytes.length > 4 && bytes.readUInt32LE(0) === 0xcafedada ? bytes : undefined
}

