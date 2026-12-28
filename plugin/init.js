// @ts-check
// `orivon-sdk init` in a folder that holds a jar, or a Maven or Gradle project: it asks what to show and what network the
// program needs, and answers the "orivon-jvm" settings of package.json, and nothing that is not needed.
import { execFileSync } from 'node:child_process'
import { existsSync, readdirSync } from 'node:fs'
import { join } from 'node:path'
import { problem } from './findings.js'
import { readDist } from './dist.js'
import { modulesOf, readImage } from './image.js'
import { inspect } from './jars.js'
import { imageOf } from './checks.js'
import { mainUses, usesOf } from './needed.js'
import { webPage } from './pages/web-address.js'

const POM = 'pom.xml'
const GRADLE = /^(?:build|settings)\.gradle(?:\.kts)?$/
/** Jars a build writes beside the program: its sources, its documentation, and the jar before shading. */
const SIDE = /(?:-sources|-javadoc|-tests)\.jar$|^original-/

/** Whether this package's Java draws windows: without java.desktop it cannot, so they are not offered as the default. */
function canDraw () {
  const image = imageOf(readDist(process.env).dist)
  return image === undefined || modulesOf(readImage(image)).includes('java.desktop')
}

const jarsIn = (dir) => {
  try {
    return readdirSync(dir).filter((name) => name.endsWith('.jar') && !name.startsWith('.') && !SIDE.test(name)).sort()
  } catch {
    return []
  }
}

/** The command that builds a Maven or Gradle project, its own wrapper first. */
function builder (dir) {
  const windows = process.platform === 'win32'
  const wrapper = (name, fallback) => (existsSync(join(dir, windows ? `${name}.cmd` : name)) ? (windows ? `${name}.cmd` : `./${name}`) : fallback)
  if (existsSync(join(dir, POM))) return { command: wrapper('mvnw', 'mvn'), args: ['-q', '-DskipTests', 'package'], out: 'target' }
  if (readdirSync(dir).some((name) => GRADLE.test(name))) return { command: wrapper('gradlew', 'gradle'), args: ['-q', 'jar'], out: 'build/libs' }
  return undefined
}

/** The jars a project of this folder has, those its build made where the folder holds none. */
function candidates (dir, build) {
  const top = jarsIn(dir)
  if (top.length > 0) return top
  return build === undefined ? [] : jarsIn(join(dir, build.out)).map((name) => `${build.out}/${name}`)
}

const PORTS = /^\d{4,5}(?:\s*,\s*\d{4,5})*$/
const portsOf = (text) => text.split(',').map((one) => one.trim())
const inRange = (port) => Number(port) >= 1024 && Number(port) <= 65535

const netCheck = (value) => (['none', 'web', 'any'].includes(value) || /^\d{1,5}(?:\s*,\s*\d{1,5})*$/.test(value) ? undefined : 'answer none, web, any, or port numbers such as 5432,6667')
const listenCheck = (value) => {
  const text = value.replace(/^network\s+/, '')
  return value === 'none' || (PORTS.test(text) && portsOf(text).every(inRange)) ? undefined : 'answer none, port numbers from 1024 such as 8080, or "network 8080" to let other devices connect'
}
const showCheck = (value) => (value === 'console' || value === 'window' || webPage(value) !== undefined
  ? undefined
  : 'answer console, window, or the address of the page the program serves, such as http://localhost:8080/ (a port from 1024)')

/** `"net"` of a manifest from the two answers, or undefined for none. */
export function netFrom (connect, listen) {
  const tcp = {}
  if (connect === 'web') tcp.connect = ['*:80', '*:443']
  else if (connect === 'any') tcp.connect = ['*:*']
  else if (connect !== 'none') tcp.connect = portsOf(connect).map((port) => `*:${port}`)
  if (listen !== 'none') {
    const network = /^network\s+/.test(listen)
    tcp.listen = { [network ? 'network' : 'local']: portsOf(listen.replace(/^network\s+/, '')) }
  }
  return Object.keys(tcp).length === 0 ? undefined : { tcp }
}

const failed = (file, what) => ({ findings: [problem(file, what)] })

async function init ({ dir, ask, say }) {
  const build = builder(dir)
  let jars = candidates(dir, build)
  if (jars.length === 0 && build !== undefined) {
    const run = await ask({ key: 'build', label: `There is no jar yet. Build it now with "${[build.command, ...build.args].join(' ')}"? (yes/no)`, fallback: 'yes', check: (value) => (/^(?:y|yes|n|no)$/i.test(value) ? undefined : 'answer yes or no') })
    if (run === undefined) return { findings: [problem('package.json', 'no jar')] }
    if (/^y/i.test(run)) {
      try {
        execFileSync(build.command, build.args, { cwd: dir, stdio: 'inherit', shell: process.platform === 'win32' })
      } catch (error) {
        return failed(build.command, `the build failed (${error.message.split('\n')[0]}): fix it, then run orivon-sdk init again`)
      }
      jars = candidates(dir, build)
    }
  }
  if (jars.length === 0) return failed('package.json', build === undefined ? 'there is no .jar here: build one (jar --create --file app.jar --main-class Main *.class), then run orivon-sdk init again' : `the build made no jar in ${build.out}/: run it, then orivon-sdk init again`)

  let jar = jars[0]
  if (jars.length > 1) {
    jar = await ask({ key: 'jar', label: `Which jar is the program (${jars.join(', ')})`, fallback: jar, check: (value) => (existsSync(join(dir, value)) && value.endsWith('.jar') ? undefined : `${value} is no jar here`) })
    if (jar === undefined) return { findings: [problem('package.json', 'no jar')] }
  } else {
    say(`The program is ${jar}.`)
  }

  const file = join(dir, jar)
  let facts
  try {
    facts = inspect(file)
  } catch (error) {
    return failed(jar, `this jar cannot be read: ${error.message}`)
  }
  if (facts.mainClass === '') return failed(jar, 'its manifest names no Main-Class, so "java -jar" cannot start it: build the jar with one (jar --main-class app.Main, the Maven jar plugin\'s <mainClass>, or Gradle\'s jar manifest)')
  const uses = usesOf([file])
  const main = mainUses(file, facts.mainClass)
  const guess = canDraw() && main.windows ? 'window' : (main.listens ? 'http://localhost:8080/' : 'console')

  const show = await ask({
    key: 'show',
    label: `What should the page show: console (text in a terminal), window (the program's windows), or the address of the web page the program serves${main.listens ? ' (the program listens: give its port, not 8080 if it differs)' : ''}`,
    fallback: guess,
    check: showCheck
  })
  if (show === undefined) return { findings: [problem('package.json', 'no answer')] }
  const connect = await ask({
    key: 'net',
    label: `Which servers on the internet does it call: none, web (websites, ports 80 and 443), any (every computer, every port), or port numbers${uses.connects ? ' (the jar holds code that connects)' : ''}`,
    fallback: 'none',
    check: netCheck
  })
  if (connect === undefined) return { findings: [problem('package.json', 'no answer')] }
  const listen = await ask({
    key: 'listen',
    label: `Which ports should others connect to it on: none, numbers (programs on this computer), or "network 8080" (other devices too)${webPage(show) === undefined ? (uses.listens ? ' (the jar holds code that listens)' : '') : ' (the page\'s own port is asked already)'}`,
    fallback: 'none',
    check: listenCheck
  })
  if (listen === undefined) return { findings: [problem('package.json', 'no answer')] }
  const net = netFrom(connect, listen)

  const settings = { jar, show, ...(net === undefined ? {} : { net }) }
  if (net !== undefined) say('The person who opens the site is asked for this permission before the program gets it.')
  return { package: { 'orivon-jvm': settings } }
}

/** @type {{ api: 1, flags: string[], claims: (folder: any) => boolean, init: (app: any) => Promise<object> }} */
export default {
  api: 1,
  flags: ['jar', 'show', 'net', 'listen', 'build'],
  claims: ({ files }) => files.some((name) => !name.includes('/') && (name.endsWith('.jar') || name === POM || GRADLE.test(name))),
  init
}
