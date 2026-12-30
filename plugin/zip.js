// @ts-check
// Enough of a zip reader for a jar: the list of its entries, and the first bytes of one. No jar is unpacked.
import { closeSync, fstatSync, openSync, readSync } from 'node:fs'
import { constants, inflateRawSync } from 'node:zlib'

const END = 0x06054b50
const END64 = 0x06064b50
const LOCATOR64 = 0x07064b50
const CENTRAL = 0x02014b50

/** `source` is an open file, or the bytes of a zip held inside another. */
function bytesAt (source, position, length) {
  if (Buffer.isBuffer(source)) {
    if (position < 0 || position + length > source.length) throw new Error('the zip ends too early')
    return source.subarray(position, position + length)
  }
  const out = Buffer.alloc(length)
  let done = 0
  while (done < length) {
    const read = readSync(source, out, done, length - done, position + done)
    if (read === 0) throw new Error('the zip ends too early')
    done += read
  }
  return out
}

/** Where the central directory is: `base` is what stands before the zip in the file, as a script at the head of a jar. */
function directory (file, size) {
  const tail = bytesAt(file, size - Math.min(size, 65557), Math.min(size, 65557))
  let at = tail.length - 22
  while (at >= 0 && tail.readUInt32LE(at) !== END) at -= 1
  if (at < 0) throw new Error('it is no zip file')
  const end = size - tail.length + at
  let count = tail.readUInt16LE(at + 10)
  let length = tail.readUInt32LE(at + 12)
  let offset = tail.readUInt32LE(at + 16)
  let stop = end
  if (count === 0xffff || length === 0xffffffff || offset === 0xffffffff) {
    const locator = bytesAt(file, end - 20, 20)
    if (locator.readUInt32LE(0) !== LOCATOR64) throw new Error('its zip64 end is missing')
    // The locator's offset counts from the zip's start, so the record is looked for where it must stand: before the locator.
    stop = end - 20 - 56
    const record = bytesAt(file, stop, 56)
    if (record.readUInt32LE(0) !== END64) throw new Error('its zip64 end is missing')
    count = Number(record.readBigUInt64LE(32))
    length = Number(record.readBigUInt64LE(40))
    offset = Number(record.readBigUInt64LE(48))
  }
  return { count, length, offset, base: stop - length - offset }
}

/**
 * The entries of the zip at `path`, or of the zip `path` holds where it is bytes; `read(entry, atMost)` answers the first bytes of one, or all of it when `atMost` is
 * left out. Call `close` when done.
 */
export function openZip (path) {
  const held = Buffer.isBuffer(path)
  const file = held ? path : openSync(path, 'r')
  const close = () => { if (!held) closeSync(file) }
  try {
    const { count, length, offset, base } = directory(file, held ? file.length : fstatSync(file).size)
    const all = bytesAt(file, base + offset, length)
    const entries = []
    let at = 0
    for (let i = 0; i < count; i++) {
      if (all.readUInt32LE(at) !== CENTRAL) throw new Error('its central directory is broken')
      const method = all.readUInt16LE(at + 10)
      let compressed = all.readUInt32LE(at + 20)
      let local = all.readUInt32LE(at + 42)
      const nameLength = all.readUInt16LE(at + 28)
      const extraLength = all.readUInt16LE(at + 30)
      const name = all.toString('utf8', at + 46, at + 46 + nameLength)
      if (compressed === 0xffffffff || local === 0xffffffff) {
        for (let e = at + 46 + nameLength; e < at + 46 + nameLength + extraLength; e += 4 + all.readUInt16LE(e + 2)) {
          if (all.readUInt16LE(e) !== 1) continue
          let field = e + 4
          if (all.readUInt32LE(at + 24) === 0xffffffff) field += 8
          if (compressed === 0xffffffff) { compressed = Number(all.readBigUInt64LE(field)); field += 8 }
          if (local === 0xffffffff) local = Number(all.readBigUInt64LE(field))
          break
        }
      }
      entries.push({ name, method, compressed, local })
      at += 46 + nameLength + extraLength + all.readUInt16LE(at + 32)
    }
    const read = (entry, atMost) => {
      const head = bytesAt(file, base + entry.local, 30)
      const start = base + entry.local + 30 + head.readUInt16LE(26) + head.readUInt16LE(28)
      if (entry.method === 0) return bytesAt(file, start, Math.min(entry.compressed, atMost ?? entry.compressed))
      if (entry.method !== 8) throw new Error(`${entry.name} is packed in a way Java does not read`)
      const packed = bytesAt(file, start, atMost === undefined ? entry.compressed : Math.min(entry.compressed, 4096))
      const out = inflateRawSync(packed, atMost === undefined ? {} : { finishFlush: constants.Z_SYNC_FLUSH })
      return atMost === undefined ? out : out.subarray(0, atMost)
    }
    return { entries, read, close }
  } catch (error) {
    close()
    throw error
  }
}

/** A jar inside a jar, as Spring Boot writes them, is opened as far as this. */
const DEEP = 3

/**
 * `visit(name, read, depth)` for each entry of the jar at `path` and of the jars it holds; `read(atMost)` answers its bytes. A jar
 * held that cannot be read is passed over: Java meets it only where the program opens it.
 */
export function walkJar (path, visit, depth = 0) {
  const zip = openZip(path)
  try {
    for (const entry of zip.entries) {
      visit(entry.name, (atMost) => zip.read(entry, atMost), depth)
      if (depth < DEEP && entry.name.endsWith('.jar')) {
        try {
          walkJar(zip.read(entry), visit, depth + 1)
        } catch {}
      }
    }
  } finally {
    zip.close()
  }
}
