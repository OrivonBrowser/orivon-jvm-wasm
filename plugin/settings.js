// @ts-check
// What a project says of its Java: `"orivon-jvm"` in package.json, over which the options of `plugins` in orivon.json win.
import { readFileSync, statSync } from 'node:fs'
import { isAbsolute, join, relative, resolve, sep } from 'node:path'
import { problem, warning } from './findings.js'
import { webPage } from './pages/web-address.js'

export { webPage }

export const KEY = 'orivon-jvm'
const FILE = 'package.json'
const KNOWN = ['jar', 'jars', 'files', 'show', 'args', 'vmArgs', 'net', 'nativeLibraries', 'modules', 'single']

const isFields = (value) => typeof value === 'object' && value !== null && !Array.isArray(value)
const isStrings = (value) => Array.isArray(value) && value.every((one) => typeof one === 'string')
/** An entry of "files": a path, or a path and whether the program may change what is there. */
const isEntry = (one) => typeof one === 'string' || (isFields(one) && typeof one.path === 'string' && (one.writable === undefined || typeof one.writable === 'boolean') && Object.keys(one).every((key) => key === 'path' || key === 'writable'))

/** What package.json has under the key, or undefined where it has nothing or is not JSON (the SDK says that). */
function written (dir) {
  try {
    return JSON.parse(readFileSync(join(dir, FILE), 'utf8'))[KEY]
  } catch {
    return undefined
  }
}

const isFolder = (path) => {
  try {
    return statSync(path).isDirectory()
  } catch {
    return false
  }
}

/** `jar` as a path below the project written with `/`, or as it was where it is not below it (jars.js says that). */
function plainPath (dir, jar) {
  const below = relative(dir, resolve(dir, jar)).split(sep).join('/')
  return below === '' || below === '..' || below.startsWith('../') || isAbsolute(below) ? jar : below
}

/** @returns {{ settings: any, findings: object[] }} */
export function readSettings (dir, options) {
  const own = written(dir)
  const settings = { ...(isFields(own) ? own : {}), ...options }
  const findings = []
  if (own !== undefined && !isFields(own)) findings.push(problem(FILE, `"${KEY}" is ${JSON.stringify(own)}: settings such as { "jar": "app.jar", "show": "console" } are wanted`))
  const wrong = (key, wanted) => { findings.push(problem(FILE, `"${KEY}".${key} is ${JSON.stringify(settings[key])}: ${wanted} is wanted`)); delete settings[key] }
  for (const key of Object.keys(settings)) if (!KNOWN.includes(key)) findings.push(warning(FILE, `"${KEY}".${key} is no setting of orivon-jvm-wasm and is left unused`))
  if (settings.jar !== undefined && typeof settings.jar !== 'string') wrong('jar', 'the path of a .jar file')
  else if (settings.jar !== undefined && isFolder(resolve(dir, settings.jar))) wrong('jar', 'the path of a .jar file, not of a folder (folders of jars go in "jars"),')
  // Held in one form: the page asks for the jar by this text.
  else if (settings.jar !== undefined) settings.jar = plainPath(dir, settings.jar)
  if (settings.jars !== undefined && !isStrings(settings.jars)) wrong('jars', 'a list of .jar files and folders of them')
  if (settings.files !== undefined && !(Array.isArray(settings.files) && settings.files.every(isEntry))) wrong('files', 'a list of files and folders the program reads, each a path or { "path": "...", "writable": true }')
  if (settings.args !== undefined && !isStrings(settings.args)) wrong('args', 'a list of strings')
  // Java takes the first word that is no option for the name of the class to run.
  if (settings.vmArgs !== undefined && !(isStrings(settings.vmArgs) && !settings.vmArgs.includes('-jar') && /^[-@]/.test(settings.vmArgs[0] ?? '-'))) {
    wrong('vmArgs', 'a list of options of java, such as ["-Xmx1g"] (your program\'s own go in "args", and its jar in "jar"),')
  }
  if (settings.modules !== undefined && !isStrings(settings.modules)) wrong('modules', 'a list of module names of Java, such as ["jdk.localedata"]')
  if (settings.net !== undefined && !isFields(settings.net)) wrong('net', 'the "net" of a manifest\'s capabilities')
  if (settings.single !== undefined && typeof settings.single !== 'boolean') wrong('single', 'true or false')
  if (settings.nativeLibraries !== undefined && settings.nativeLibraries !== 'optional' && !(isStrings(settings.nativeLibraries) && settings.nativeLibraries.length > 0)) wrong('nativeLibraries', 'a list of the site\'s own libraries (.so files made by scripts/jni-lib.sh), or "optional"')
  if (settings.show !== undefined && settings.show !== 'console' && settings.show !== 'window' && webPage(settings.show) === undefined) {
    wrong('show', '"console", "window", or the address of a page the program serves, such as "http://localhost:7657/" (http, the loopback, a port from 1024)')
  }
  return { settings, findings }
}

/**
 * What the site asks for: a shared memory for the program's threads, its own private files, and only the network the
 * project writes. A page the program serves is shown in the site, which takes the port's listener and `web.embed` of
 * that port of the app's own.
 */
export function manifestOf (settings) {
  const net = structuredClone(settings.net ?? {})
  const page = settings.show === undefined ? undefined : webPage(settings.show)
  const capabilities = { fs: {} }
  if (page !== undefined) {
    const tcp = (net.tcp ??= {})
    const listen = (tcp.listen ??= {})
    listen.local = [...new Set([...(listen.local ?? []), String(page.port)])]
    capabilities.web = { embed: { origins: [`http://*.localhost:${String(page.port)}`] } }
  }
  if (Object.keys(net).length > 0) capabilities.net = net
  return { crossOriginIsolated: true, capabilities }
}
