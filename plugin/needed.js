// @ts-check
// Which modules of Java the jars of a project need: what their class files name, held against the packages of the
// runtime image, then everything those modules require. This needs no JDK. It sees names written in the classes, so a
// name the program builds at run time is not seen: `"modules"` in "orivon-jvm" adds what it does not.
import { packagesOf, modulesOf, readImage } from './image.js'
import { openZip, walkJar } from './zip.js'

/** Kept beside java.base whatever the jars say: the zip file system, which `FileSystems` finds as a service. */
const ALWAYS = ['java.base', 'jdk.zipfs']
/** A name that may be a class or a package: `java/sql/Driver`, `Ljava/sql/Driver;`, `java.sql.Driver`. */
const NAME = /[A-Za-z_$][\w$]*(?:[./][\w$]+)+/g

/**
 * The strings of a class file's constant pool: `[text, literal]`, `literal` for one the code only holds as a string
 * (a `CONSTANT_String`), which names a class only where the program asks for one by that name.
 */
export function classStrings (bytes) {
  if (bytes.length < 10 || bytes.readUInt32BE(0) !== 0xcafebabe) return []
  const count = bytes.readUInt16BE(8)
  const strings = new Map()
  const literals = new Set()
  const other = new Set()
  let at = 10
  for (let i = 1; i < count; i++) {
    const tag = bytes[at++]
    if (tag === 1) {
      const length = bytes.readUInt16BE(at)
      strings.set(i, bytes.toString('utf8', at + 2, at + 2 + length))
      at += 2 + length
    } else if (tag === 5 || tag === 6) {
      at += 8
      i++
    } else if (tag === 8) {
      literals.add(bytes.readUInt16BE(at))
      at += 2
    } else if (tag === 7 || tag === 16 || tag === 19 || tag === 20) {
      other.add(bytes.readUInt16BE(at))
      at += 2
    } else if (tag === 15) at += 3
    else if (tag >= 3 && tag <= 18) at += 4
    else break
  }
  return [...strings].map(([index, text]) => [text, literals.has(index) && !other.has(index)])
}

/** The class names a class file refers to (`CONSTANT_Class`), `/` as written, arrays by their element. */
export function classRefs (bytes) {
  if (bytes.length < 10 || bytes.readUInt32BE(0) !== 0xcafebabe) return []
  const count = bytes.readUInt16BE(8)
  const strings = []
  const classes = []
  let at = 10
  for (let i = 1; i < count; i++) {
    const tag = bytes[at++]
    if (tag === 1) {
      const length = bytes.readUInt16BE(at)
      strings[i] = bytes.toString('utf8', at + 2, at + 2 + length)
      at += 2 + length
    } else if (tag === 5 || tag === 6) {
      at += 8
      i++
    } else if (tag === 7) {
      classes.push(bytes.readUInt16BE(at))
      at += 2
    } else if (tag === 8 || tag === 16 || tag === 19 || tag === 20) at += 2
    else if (tag === 15) at += 3
    else if (tag >= 3 && tag <= 18) at += 4
    else break
  }
  return classes.map((index) => strings[index]).filter(Boolean).map((name) => name.replace(/^\[+L?|;$/g, '')).filter((name) => name.includes('/'))
}

/** The package of a class entry, below the folder a fat jar or a war keeps its own classes in. */
const packageOf = (entry) => {
  const name = entry.replace(/^(?:BOOT|WEB)-INF\/classes\//, '')
  return name.slice(0, Math.max(0, name.lastIndexOf('/'))).replaceAll('/', '.')
}

/**
 * The packages the classes of the jar at `path` name (dots), but for those the jar holds itself. A string literal counts
 * only where it is the whole name of a class of `classes` (`java.sql.Driver` for `Class.forName`), so a list of package
 * names in a program, such as one that opens them to reflection, asks for nothing.
 */
export function packagesNamed (path, classes = new Set()) {
  const named = new Set()
  const own = new Set()
  const add = (dotted) => {
    const cut = dotted.lastIndexOf('.')
    if (cut > 0) named.add(dotted.slice(0, cut))
  }
  walkJar(path, (entry, read) => {
    if (!entry.endsWith('.class')) return
    own.add(packageOf(entry))
    for (const [text, literal] of classStrings(read())) {
      if (literal) {
        const dotted = text.replaceAll('/', '.')
        if (classes.has(dotted)) add(dotted)
        continue
      }
      for (let [name] of text.matchAll(NAME)) {
        if (name.startsWith('L') && name.includes('/')) name = name.slice(1)
        add(name.replaceAll('/', '.'))
      }
    }
  })
  return [...named].filter((name) => !own.has(name))
}

/** `requires` of a `module-info.class`, but for those needed only while compiling (`requires static`). */
export function requiresOf (bytes) {
  const count = bytes.readUInt16BE(8)
  const utf8 = []
  const modules = []
  let at = 10
  for (let i = 1; i < count; i++) {
    const tag = bytes[at++]
    if (tag === 1) {
      const length = bytes.readUInt16BE(at)
      utf8[i] = bytes.toString('utf8', at + 2, at + 2 + length)
      at += 2 + length
    } else if (tag === 19 || tag === 20) {
      modules[i] = bytes.readUInt16BE(at)
      at += 2
    } else if (tag === 7 || tag === 8 || tag === 16) at += 2
    else if (tag === 15) at += 3
    else if (tag === 5 || tag === 6) { at += 8; i++ } else at += 4
  }
  at += 6
  const skip = () => {
    const attributes = bytes.readUInt16BE(at)
    at += 2
    for (let a = 0; a < attributes; a++) at += 6 + bytes.readUInt32BE(at + 2)
  }
  const interfaces = bytes.readUInt16BE(at)
  at += 2 + interfaces * 2
  for (let members = 0; members < 2; members++) {
    const list = bytes.readUInt16BE(at)
    at += 2
    for (let m = 0; m < list; m++) { at += 6; skip() }
  }
  const attributes = bytes.readUInt16BE(at)
  at += 2
  for (let a = 0; a < attributes; a++) {
    if (utf8[bytes.readUInt16BE(at)] === 'Module') {
      let body = at + 6 + 6
      const requires = []
      const total = bytes.readUInt16BE(body)
      body += 2
      for (let r = 0; r < total; r++, body += 6) {
        if ((bytes.readUInt16BE(body + 2) & 0x40) === 0) requires.push(utf8[modules[bytes.readUInt16BE(body)]])
      }
      return requires
    }
    at += 6 + bytes.readUInt32BE(at + 2)
  }
  return []
}

/** The methods a class file calls, as `java/nio/charset/Charset.forName`, and the strings it holds. */
export function callsOf (bytes) {
  if (bytes.length < 10 || bytes.readUInt32BE(0) !== 0xcafebabe) return { calls: [], strings: [] }
  const count = bytes.readUInt16BE(8)
  const pool = []
  const strings = []
  const refs = []
  let at = 10
  for (let i = 1; i < count; i++) {
    const tag = bytes[at++]
    if (tag === 1) {
      const length = bytes.readUInt16BE(at)
      pool[i] = bytes.toString('utf8', at + 2, at + 2 + length)
      at += 2 + length
    } else if (tag === 5 || tag === 6) {
      at += 8
      i++
    } else if (tag === 7 || tag === 16 || tag === 19 || tag === 20) {
      pool[i] = bytes.readUInt16BE(at)
      at += 2
    } else if (tag === 8) {
      strings.push(bytes.readUInt16BE(at))
      at += 2
    } else if (tag === 9 || tag === 10 || tag === 11 || tag === 12) {
      pool[i] = [bytes.readUInt16BE(at), bytes.readUInt16BE(at + 2)]
      if (tag !== 9 && tag !== 12) refs.push(pool[i])
      at += 4
    } else if (tag === 15) at += 3
    else if (tag >= 3 && tag <= 18) at += 4
    else break
  }
  const calls = refs.map(([type, nameAndType]) => `${pool[pool[type]]}.${pool[pool[nameAndType]?.[0]]}`)
  return { calls, strings: strings.map((index) => pool[index]) }
}

/**
 * Modules a program reaches with no name of theirs in it: it asks a registry of java.base for a charset, a tool, a
 * provider or an address by a string, or for the compiler. `when` is what the class calls; `modules` what it then needs,
 * or a map of the strings it holds to them.
 */
const BY_NAME = [
  { when: /^java\/nio\/charset\/Charset\.(?:forName|isSupported|availableCharsets)$/, modules: ['jdk.charsets'] },
  { when: /^javax\/tools\/ToolProvider\.getSystemJavaCompiler$/, modules: ['jdk.compiler'] },
  { when: /^javax\/management\/remote\/JMXConnector(?:Server)?Factory\./, modules: ['java.management.rmi'] },
  { when: /^java\/util\/spi\/ToolProvider\.findFirst$/, strings: [[/^javac$/, 'jdk.compiler'], [/^javadoc$/, 'jdk.javadoc'], [/^jar$/, 'jdk.jartool'], [/^jlink$|^jmod$/, 'jdk.jlink'], [/^jdeps$|^javap$/, 'jdk.jdeps']] },
  { when: /^java\/security\/Security\.getProvider$/, strings: [[/^SunPKCS11/, 'jdk.crypto.cryptoki'], [/^XMLDSig$/, 'java.xml.crypto'], [/^SunSASL$/, 'java.security.sasl'], [/^SunJGSS$/, 'java.security.jgss']] },
  { when: /^javax\/naming\/(?:InitialContext|directory\/InitialDirContext)\./, strings: [[/^dns:/, 'jdk.naming.dns'], [/^rmi:/, 'jdk.naming.rmi']] }
]

export function modulesByName (jarFiles) {
  const found = new Set()
  for (const file of jarFiles) {
    walkJar(file, (name, read) => {
      if (!name.endsWith('.class')) return
      const { calls, strings } = callsOf(read())
      for (const rule of BY_NAME) {
        if (!calls.some((call) => rule.when.test(call))) continue
        for (const module of rule.modules ?? []) found.add(module)
        for (const [pattern, module] of rule.strings ?? []) if (strings.some((text) => pattern.test(text))) found.add(module)
      }
    })
  }
  return [...found]
}

/**
 * The modules of the image `bytes` that `jarFiles` and `asked` need.
 * @returns {{ modules: string[], missing: Map<string, string[]> }} `missing`: a module the jars name that this Java does
 * not hold, by the packages that named it.
 */
export function neededModules (bytes, jarFiles, asked = []) {
  const image = readImage(bytes)
  const present = new Set(modulesOf(image))
  const owner = new Map([...packagesOf(image, bytes)].map(([name, modules]) => [name, modules[0]]))
  const classes = new Set(image.entries.filter((entry) => present.has(entry.module) && entry.extension === 'class').map((entry) => `${entry.parent.replaceAll('/', '.')}.${entry.base}`))
  const wanted = new Set([...ALWAYS, ...asked].filter((name) => present.has(name)))
  const missing = new Map()
  for (const name of asked) if (!present.has(name)) missing.set(name, [])
  for (const module of modulesByName(jarFiles)) if (present.has(module)) wanted.add(module)
  for (const file of jarFiles) {
    for (const name of packagesNamed(file, classes)) {
      const module = owner.get(name)
      if (module !== undefined) wanted.add(module)
      else if (ABSENT.some((one) => name === one || name.startsWith(`${one}.`))) {
        const list = missing.get(absentModule(name)) ?? []
        if (!list.includes(name)) missing.set(absentModule(name), [...list, name])
      }
    }
  }
  const descriptor = (module) => image.entries.find((entry) => entry.module === module && entry.parent === '' && entry.base === 'module-info')
  const queue = [...wanted]
  while (queue.length > 0) {
    const entry = descriptor(queue.shift())
    if (entry === undefined) continue
    for (const required of requiresOf(bytes.subarray(entry.at, entry.at + entry.size))) {
      if (!present.has(required) || wanted.has(required)) continue
      wanted.add(required)
      queue.push(required)
    }
  }
  return { modules: [...wanted].sort(), missing }
}

/** Packages of modules a build of this Java may lack, so that a jar which names them is told so. */
const ABSENT_MODULES = { 'java.awt': 'java.desktop', 'javax.swing': 'java.desktop', 'javax.imageio': 'java.desktop', 'javax.sound': 'java.desktop', 'java.beans': 'java.desktop', 'javax.print': 'java.desktop', 'javafx': 'javafx' }
const ABSENT = Object.keys(ABSENT_MODULES)
const absentModule = (name) => ABSENT_MODULES[ABSENT.find((one) => name === one || name.startsWith(`${one}.`))]

/** What a jar's classes name that a site must be told of: the sockets it opens and the ports it listens on. */
const USES = {
  connects: /^(?:java\/net\/(?:Socket|DatagramSocket|HttpURLConnection|MulticastSocket)|java\/net\/http\/HttpClient|javax\/net\/ssl\/SSLSocketFactory|java\/nio\/channels\/(?:SocketChannel|DatagramChannel))$/,
  listens: /^(?:java\/net\/ServerSocket|java\/nio\/channels\/ServerSocketChannel|com\/sun\/net\/httpserver\/.+|javax\/net\/ssl\/SSLServerSocket(?:Factory)?)$/
}

/** What the class `java -jar` starts names itself, as a `usesOf` of it alone: what a library of the jar can do says nothing of that. */
export function mainUses (file, mainClass) {
  const zip = openZip(file)
  try {
    const entry = zip.entries.find((one) => one.name === `${mainClass.replaceAll('.', '/')}.class`)
    const names = entry === undefined ? [] : classStrings(zip.read(entry)).filter(([, literal]) => !literal).map(([text]) => text)
    return {
      windows: names.some((text) => /(?:javax\/swing|java\/awt\/(?:Frame|Window|Dialog)|javafx\/application)/.test(text)),
      listens: names.some((text) => USES.listens.test(text))
    }
  } finally {
    zip.close()
  }
}

export function usesOf (jarFiles) {
  const uses = { connects: false, listens: false }
  for (const file of jarFiles) {
    walkJar(file, (entry, read) => {
      if (!entry.endsWith('.class') || entry.startsWith('META-INF/') || (uses.connects && uses.listens)) return
      for (const [text, literal] of classStrings(read())) {
        if (literal) continue
        for (const [kind, pattern] of Object.entries(USES)) if (!uses[kind] && pattern.test(text)) uses[kind] = true
      }
    })
  }
  return uses
}

/** Packages the jars name that neither they nor this Java hold: what `java -jar` would fail on with NoClassDefFoundError. */
export function unheld (bytes, jarFiles) {
  const image = readImage(bytes)
  const held = new Set([...packagesOf(image, bytes).keys()])
  for (const file of jarFiles) walkJar(file, (entry) => { if (entry.endsWith('.class')) held.add(packageOf(entry)) })
  const missing = new Set()
  for (const file of jarFiles) {
    walkJar(file, (entry, read) => {
      if (!entry.endsWith('.class') || entry.startsWith('META-INF/')) return
      for (const ref of classRefs(read())) {
        const name = ref.slice(0, ref.lastIndexOf('/')).replaceAll('/', '.')
        if (!held.has(name) && !/^(?:java|javax|jdk|sun|com\.sun|netscape|org\.w3c|org\.xml|org\.ietf)\b/.test(name)) missing.add(name)
      }
    })
  }
  return [...missing].sort()
}
