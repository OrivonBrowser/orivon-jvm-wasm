// SPDX-License-Identifier: MIT
// PNG files of whole colours (8 bits, RGB), as the stored pictures are: written small, read back what this wrote.
import { deflateSync, inflateSync, crc32 } from 'node:zlib'

const SIGNATURE = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10])

function chunk (type, data) {
  const body = Buffer.concat([Buffer.from(type), data])
  const out = Buffer.alloc(body.length + 8)
  out.writeUInt32BE(data.length, 0)
  body.copy(out, 4)
  out.writeUInt32BE(crc32(body), body.length + 4)
  return out
}

/** `rgba`: width * height * 4 bytes; the alpha is left out. Rows are stored as the difference to the one above. */
export function encode ({ width, height, rgba }) {
  const stride = width * 3 + 1
  const raw = Buffer.alloc(stride * height)
  for (let y = 0; y < height; y++) {
    raw[y * stride] = 2
    for (let x = 0; x < width; x++) {
      for (let c = 0; c < 3; c++) {
        const at = (y * width + x) * 4 + c
        raw[y * stride + 1 + x * 3 + c] = rgba[at] - (y > 0 ? rgba[at - width * 4] : 0)
      }
    }
  }
  const head = Buffer.alloc(13)
  head.writeUInt32BE(width, 0)
  head.writeUInt32BE(height, 4)
  head.set([8, 2, 0, 0, 0], 8)
  return Buffer.concat([SIGNATURE, chunk('IHDR', head), chunk('IDAT', deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))])
}

export function decode (file) {
  if (!file.subarray(0, 8).equals(SIGNATURE)) throw new Error('not a PNG')
  const parts = []
  let width = 0, height = 0
  for (let at = 8; at < file.length;) {
    const length = file.readUInt32BE(at), type = file.toString('latin1', at + 4, at + 8), data = file.subarray(at + 8, at + 8 + length)
    if (type === 'IHDR') {
      width = data.readUInt32BE(0)
      height = data.readUInt32BE(4)
      if (data[8] !== 8 || data[9] !== 2 || data[12] !== 0) throw new Error('a PNG this does not read: only 8 bit RGB, as encode() writes')
    } else if (type === 'IDAT') parts.push(data)
    at += length + 12
  }
  const raw = inflateSync(Buffer.concat(parts)), stride = width * 3 + 1
  const rgba = new Uint8Array(width * height * 4)
  for (let y = 0; y < height; y++) {
    if (raw[y * stride] !== 2) throw new Error('a PNG this does not read: its rows are stored another way')
    for (let x = 0; x < width; x++) {
      const at = (y * width + x) * 4
      for (let c = 0; c < 3; c++) rgba[at + c] = raw[y * stride + 1 + x * 3 + c] + (y > 0 ? rgba[at + c - width * 4] : 0)
      rgba[at + 3] = 255
    }
  }
  return { width, height, rgba }
}
