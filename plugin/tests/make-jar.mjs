// A jar written from its entries, stored: what the tests ship, with no Java to make it.
import { writeFileSync } from 'node:fs'
import { crc32 } from 'node:zlib'

export function makeJar (path, entries) {
  const locals = []
  const centrals = []
  let at = 0
  for (const [name, data] of Object.entries(entries)) {
    const bytes = Buffer.from(data)
    const fileName = Buffer.from(name)
    const head = Buffer.alloc(30)
    head.writeUInt32LE(0x04034b50, 0)
    head.writeUInt16LE(20, 4)
    head.writeUInt32LE(crc32(bytes), 14)
    head.writeUInt32LE(bytes.length, 18)
    head.writeUInt32LE(bytes.length, 22)
    head.writeUInt16LE(fileName.length, 26)
    const central = Buffer.alloc(46)
    central.writeUInt32LE(0x02014b50, 0)
    head.copy(central, 6, 4, 30)
    central.writeUInt32LE(at, 42)
    locals.push(head, fileName, bytes)
    centrals.push(central, fileName)
    at += 30 + fileName.length + bytes.length
  }
  const directory = Buffer.concat(centrals)
  const end = Buffer.alloc(22)
  end.writeUInt32LE(0x06054b50, 0)
  end.writeUInt16LE(Object.keys(entries).length, 8)
  end.writeUInt16LE(Object.keys(entries).length, 10)
  end.writeUInt32LE(directory.length, 12)
  end.writeUInt32LE(at, 16)
  writeFileSync(path, Buffer.concat([...locals, directory, end]))
}

/** The head of a class file of the class format `major`. */
export const classHead = (major) => Buffer.from([0xca, 0xfe, 0xba, 0xbe, 0, 0, major >> 8, major & 255, 0, 0])
