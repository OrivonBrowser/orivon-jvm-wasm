// @ts-check
// A smaller `lib/modules`: the image of a Java runtime ("jimage") with only some of its modules, written by us so a
// developer needs no JDK (and no jlink of exactly our version). The browser refuses a site file over 64 MiB and the whole
// runtime's image is about 120 MB, so a site never ships all of it.
//
// The format (little endian, as the wasm program reads it): header, a perfect-hash `redirect` table, the `offsets` of each
// location, the locations (attribute streams), a string table, the data. Directory entries `/modules/...` hold the offsets
// of their children's locations; `/packages/<p>` holds pairs (flags, string offset of a module that has the package).

const MAGIC = 0xcafedada
const HEADER = 28
const MULTIPLIER = 0x01000193
const MODULE = 1
const PARENT = 2
const BASE = 3
const EXTENSION = 4
const OFFSET = 5
const COMPRESSED = 6
const UNCOMPRESSED = 7

/** Hash of the jimage format: `seed` starts at the multiplier and takes each byte of the name. */
function hash (bytes, seed = MULTIPLIER) {
  let value = seed
  for (const byte of bytes) value = (Math.imul(value, MULTIPLIER) ^ byte) >>> 0
  return value & 0x7fffffff
}

/**
 * @returns the entries of an image: `{ name, module, parent, base, extension, at, size, locationOffset }`.
 */
export function readImage (bytes) {
  const u = (at) => bytes.readUInt32LE(at)
  if (bytes.length < HEADER || u(0) !== MAGIC) throw new Error('lib/modules is no Java runtime image of this format')
  const count = u(16)
  const offsets = HEADER + count * 4
  const locations = offsets + count * 4
  const strings = locations + u(20)
  const data = strings + u(24)
  const string = (at) => bytes.toString('utf8', strings + at, bytes.indexOf(0, strings + at))
  const entries = []
  for (let i = 0; i < count; i++) {
    const locationOffset = u(offsets + i * 4)
    let at = locations + locationOffset
    const attributes = [0, 0, 0, 0, 0, 0, 0, 0]
    for (let head = bytes[at++]; head >> 3 !== 0; head = bytes[at++]) {
      let value = 0
      for (let k = (head & 7) + 1; k > 0; k--) value = value * 256 + bytes[at++]
      attributes[head >> 3] = value
    }
    if (attributes[COMPRESSED] !== 0) throw new Error('lib/modules holds compressed resources, which are not read here')
    const [module, parent, base, extension] = [MODULE, PARENT, BASE, EXTENSION].map((kind) => string(attributes[kind]))
    const name = `${module === '' ? '' : `/${module}/`}${parent === '' ? '' : `${parent}/`}${base}${extension === '' ? '' : `.${extension}`}`
    entries.push({ name, module, parent, base, extension, at: data + attributes[OFFSET], size: attributes[UNCOMPRESSED], locationOffset })
  }
  return { entries, string, header: { major: u(4), flags: u(8) } }
}

/** What a `/packages/<p>` entry says: the modules that hold the package. */
export function packagesOf (image, bytes) {
  const found = new Map()
  for (const entry of image.entries) {
    if (entry.module !== 'packages') continue
    const modules = []
    for (let at = 0; at + 8 <= entry.size; at += 8) modules.push(image.string(bytes.readUInt32LE(entry.at + at + 4)))
    if (modules.length > 0) found.set(entry.base, modules)
  }
  return found
}

/** The modules an image holds. */
export const modulesOf = (image) => [...new Set(image.entries.map((entry) => entry.module).filter((name) => name !== '' && name !== 'modules' && name !== 'packages'))]

const location = (values) => {
  const out = []
  for (let kind = 1; kind < values.length; kind++) {
    const value = values[kind]
    if (value === 0) continue
    const digits = []
    for (let rest = value; rest > 0; rest = Math.floor(rest / 256)) digits.unshift(rest % 256)
    out.push(kind * 8 + digits.length - 1, ...digits)
  }
  out.push(0)
  return out
}

/** The class of java.base jlink writes to list the modules it linked: with modules gone, it would promise classes that are not there. */
const SYSTEM_MODULES_MAP = '/java.base/jdk/internal/module/SystemModulesMap.class'

/**
 * Makes `allSystemModules()` and `defaultSystemModules()` of that class answer null, as they do in a JDK jlink never
 * touched, so the module graph is read from the module descriptors of this image. `new; dup; invokespecial; areturn`
 * becomes `aconst_null; nop...; areturn`, the same length, so nothing else in the class moves.
 */
function forgetLinkedModules (bytes) {
  let patched = 0
  for (let at = 0; at + 8 <= bytes.length; at++) {
    if (bytes[at] === 0xbb && bytes[at + 3] === 0x59 && bytes[at + 4] === 0xb7 && bytes[at + 7] === 0xb0) {
      bytes.set([0x01, 0, 0, 0, 0, 0, 0, 0xb0], at)
      patched++
    }
  }
  if (patched !== 2) throw new Error(`${SYSTEM_MODULES_MAP} is not the class expected here (${String(patched)} of 2 methods found)`)
}

/** Which slot each name takes, as the lookup of the format finds it: redirect[hash % n] is `-slot-1`, or the seed that separates the names of one bucket. */
function perfectHash (names) {
  const count = names.length
  const buckets = Array.from({ length: count }, () => [])
  names.forEach((name, index) => buckets[hash(name) % count].push(index))
  const redirect = new Int32Array(count)
  const slots = new Int32Array(count).fill(-1)
  const order = buckets.map((bucket, at) => at).filter((at) => buckets[at].length > 0).sort((a, b) => buckets[b].length - buckets[a].length)
  let free = 0
  for (const at of order) {
    const bucket = buckets[at]
    if (bucket.length === 1) {
      while (slots[free] !== -1) free++
      slots[free] = bucket[0]
      redirect[at] = -free - 1
      continue
    }
    for (let seed = 1; ; seed++) {
      if (seed > 1 << 20) throw new Error('no perfect hash found for the image')
      const taken = []
      for (const index of bucket) {
        const slot = hash(names[index], seed) % count
        if (slots[slot] !== -1) break
        slots[slot] = index
        taken.push(slot)
      }
      if (taken.length === bucket.length) { redirect[at] = seed; break }
      for (const slot of taken) slots[slot] = -1
    }
  }
  return { redirect, slots }
}

/** `bytes` with only the modules of `keep`; java.base is always kept. */
export function subsetImage (bytes, keep) {
  const image = readImage(bytes)
  const dropped = modulesOf(image).some((name) => name !== 'java.base' && !keep.includes(name))
  const wanted = new Set([...keep, 'java.base'])
  const word = (at) => bytes.readUInt32LE(at)
  const byLocation = new Map(image.entries.map((entry) => [entry.locationOffset, entry]))
  // A directory of /modules or /packages stays where something below it does.
  const memo = new Map()
  const stays = (entry) => {
    if (memo.has(entry)) return memo.get(entry)
    let result
    if (entry.module === 'packages') result = [...packagePairs(entry)].length > 0
    else if (entry.module === 'modules') result = children(entry).some(stays) || (entry.base.split('/').length === 1 && wanted.has(entry.base))
    else if (entry.module === '') result = children(entry).length === 0 || children(entry).some(stays)
    // `_the.*` are the build's own notes, left in the module folders jmod reads: 3 MB of them, naming the build's paths.
    else result = wanted.has(entry.module) && !(entry.base === '_the' || entry.base.startsWith('_the.'))
    memo.set(entry, result)
    return result
  }
  const isDirectory = (entry) => entry.module === 'modules' || entry.module === 'packages' || entry.module === ''
  const children = (entry) => {
    const list = []
    for (let at = 0; at + 4 <= entry.size; at += 4) {
      const child = byLocation.get(word(entry.at + at))
      if (child !== undefined) list.push(child)
    }
    return list
  }
  function * packagePairs (entry) {
    for (let at = 0; at + 8 <= entry.size; at += 8) {
      const name = image.string(word(entry.at + at + 4))
      if (wanted.has(name)) yield [word(entry.at + at), name]
    }
  }

  const kept = image.entries.filter(stays)
  const strings = [Buffer.from([0])]
  let stringsSize = 1
  const stringAt = new Map([['', 0]])
  const string = (text) => {
    let at = stringAt.get(text)
    if (at === undefined) {
      at = stringsSize
      stringAt.set(text, at)
      const encoded = Buffer.from(`${text}\0`, 'utf8')
      strings.push(encoded)
      stringsSize += encoded.length
    }
    return at
  }
  // The format gives these strings fixed places (ImageStrings): a reader tells a directory from a resource by them.
  for (const fixed of ['class', 'modules', 'packages']) string(fixed)
  const parts = kept.map((entry) => [MODULE, PARENT, BASE, EXTENSION].map((kind) => string([entry.module, entry.parent, entry.base, entry.extension][kind - 1])))
  // Module names a package list points at are strings of their own.
  for (const entry of kept) if (entry.module === 'packages') for (const [, name] of packagePairs(entry)) string(name)

  // Sizes of directory entries are known before their content; the content holds location offsets, known after.
  const sizeOf = (entry) => entry.module === 'packages' && entry.parent === '' && entry.size > 0 && isPackageList(entry)
    ? [...packagePairs(entry)].length * 8
    : (isDirectory(entry) ? children(entry).filter(stays).length * 4 : entry.size)
  function isPackageList (entry) { return entry.base !== 'packages' && entry.name !== '/packages' && entry.name.startsWith('/packages/') }
  const sizes = kept.map(sizeOf)

  const dataAt = []
  let dataSize = 0
  for (const size of sizes) { dataAt.push(dataSize); dataSize += size }

  let locationsSize = 1
  const offsets = []
  const blobs = kept.map((entry, i) => {
    const [module, parent, base, extension] = parts[i]
    const blob = location([0, module, parent, base, extension, dataAt[i], 0, sizes[i]])
    offsets.push(locationsSize)
    locationsSize += blob.length
    return blob
  })
  const newOffset = new Map(kept.map((entry, i) => [entry, offsets[i]]))

  const data = Buffer.alloc(dataSize)
  kept.forEach((entry, i) => {
    let at = dataAt[i]
    if (isPackageList(entry) && entry.module === 'packages') {
      for (const [flags, name] of packagePairs(entry)) { data.writeUInt32LE(flags, at); data.writeUInt32LE(stringAt.get(name) ?? 0, at + 4); at += 8 }
    } else if (isDirectory(entry)) {
      for (const child of children(entry)) if (stays(child)) { data.writeUInt32LE(newOffset.get(child) ?? 0, at); at += 4 }
    } else {
      bytes.copy(data, at, entry.at, entry.at + entry.size)
      if (entry.name === SYSTEM_MODULES_MAP && dropped) forgetLinkedModules(data.subarray(at, at + entry.size))
    }
  })

  const { redirect, slots } = perfectHash(kept.map((entry) => Buffer.from(entry.name, 'utf8')))
  const count = kept.length
  const head = Buffer.alloc(HEADER)
  head.writeUInt32LE(MAGIC, 0)
  head.writeUInt32LE(image.header.major, 4)
  head.writeUInt32LE(image.header.flags, 8)
  head.writeUInt32LE(count, 12)
  head.writeUInt32LE(count, 16)
  head.writeUInt32LE(locationsSize, 20)
  head.writeUInt32LE(stringsSize, 24)
  const tables = Buffer.alloc(count * 8)
  redirect.forEach((value, i) => tables.writeInt32LE(value, i * 4))
  slots.forEach((entry, slot) => tables.writeUInt32LE(offsets[entry], count * 4 + slot * 4))
  return Buffer.concat([head, tables, Buffer.from([0]), ...blobs.map((blob) => Buffer.from(blob)), ...strings, data])
}
