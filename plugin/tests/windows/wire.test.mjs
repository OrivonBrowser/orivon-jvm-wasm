// SPDX-License-Identifier: MIT
// The protocol's reader and writers, on what the C half sends (fixtures/recorded.bin), cut anywhere, and on streams
// that break the rules.
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { createReader, eventMessage, presentedMessage, ProtocolError, screenMessage } from '../../runtime/windows-wire.js';
import { commandBytes, pixelBytes } from '../../demo/stand-in.js';

const fixture = (name) => readFileSync(new URL(`fixtures/${name}`, import.meta.url));
const stream = new Uint8Array(fixture('recorded.bin'));
const picture = fixture('recorded.picture').toString().trim();

/** Reads pieces and keeps what came: the commands and the picture of window 1. */
function collect(pieces) {
  const commands = [];
  let canvas = null, width = 0, pictures = 0;
  const reader = createReader({
    command: (c) => commands.push(c),
    pixelBuffer: ({ w, h }) => new Uint8Array(w * h * 4),
    pixels(info, data) {
      pictures++;
      if (!canvas) [canvas, width] = [new Uint8Array(info.width * info.height * 4), info.width];
      for (let row = 0; row < info.h; row++) canvas.set(data.subarray(row * info.w * 4, (row + 1) * info.w * 4), ((info.y + row) * width + info.x) * 4);
    },
  });
  for (const piece of pieces) reader.push(piece);
  reader.end();
  let hex = '';
  for (let i = 0; i < canvas.length; i += 4) hex += ((canvas[i] << 16) | (canvas[i + 1] << 8) | canvas[i + 2]).toString(16).padStart(6, '0');
  return { commands, pictures, hex };
}

const whole = collect([stream]);

test('what the C half sends is read as it means', () => {
  assert.equal(whole.hex, picture);
  assert.equal(whole.pictures, 3);
  assert.deepEqual(whole.commands.map((c) => c.op), [1, 4, 10, 2, 3, 8, 13, 15, 16, 14]);
  assert.equal(whole.commands[1].text, 'Recorded \u00e9 \ud834\udd1e');
});

test('two pieces cut at every byte boundary, and one byte at a time', () => {
  for (let at = 1; at < stream.length; at++) assert.deepEqual(collect([stream.subarray(0, at), stream.subarray(at)]), whole, `cut at ${at}`);
  assert.deepEqual(collect(Array.from(stream, (_, i) => stream.subarray(i, i + 1))), whole);
});

test('a type nobody knows is skipped by its length', () => {
  const unknown = new Uint8Array([3, 0, 0, 0, 99, 0, 0, 0, 1, 2, 3, 0, 0, 0, 0, 77, 0, 0, 0]);
  const got = collect([unknown, stream]);
  assert.equal(got.hex, picture);
});

const reading = (bytes, end = true) => () => {
  const reader = createReader({ command() {}, pixels() {}, pixelBuffer: ({ w, h }) => new Uint8Array(w * h * 4) });
  reader.push(bytes);
  if (end) reader.end();
};
const header = (length, type) => new Uint8Array(new Uint32Array([length, type]).buffer);
const edited = (bytes, at, value) => {
  const copy = bytes.slice();
  new DataView(copy.buffer).setInt32(at, value, true);
  return copy;
};

test('a stream that breaks the rules says which, at once', () => {
  const pixels = pixelBytes(1, 4, 4, 0, 0, 2, 2, new Uint8Array(16));
  const bad = [
    [header(27, 17), /COMMAND of 27 bytes/],
    [header(0xffffffff, 17), /COMMAND/],
    [edited(commandBytes(4, 1, 0, 0, 0, 0, 'hi'), 32, 3), /text of 3 units/],
    [edited(commandBytes(3, 1), 32, -2), /-2 units/],
    [header(8, 18), /no place for its/],
    [edited(pixels, 20, 3), /rectangle 3,0 2x2 in a window of 4x4/],
    [edited(pixels, 12, 100000), /window of 100000x4/],
    [edited(pixels, 28, 0), /rectangle/],
    [edited(pixels, 0, 40), /PIXELS of 40 bytes/],
    [header(1 << 30, 5), /type 5 says it is/],
    [header(8, 17).subarray(0, 5), /middle of a message/],
    [pixels.subarray(0, pixels.length - 1), /middle of a message/],
  ];
  for (const [bytes, message] of bad) assert.throws(reading(bytes), { name: 'ProtocolError', message });
  // And it stays broken.
  const reader = createReader({ command() {}, pixels() {}, pixelBuffer: () => new Uint8Array(0) });
  assert.throws(() => reader.push(header(1, 17)), ProtocolError);
  assert.throws(() => reader.push(new Uint8Array(8)), ProtocolError);
});

test('the page writes what J2 says', () => {
  assert.deepEqual([...screenMessage(800, 600, 150)], [12, 0, 0, 0, 1, 0, 0, 0, 32, 3, 0, 0, 88, 2, 0, 0, 150, 0, 0, 0]);
  assert.deepEqual([...presentedMessage(7)], [4, 0, 0, 0, 3, 0, 0, 0, 7, 0, 0, 0]);
  const event = eventMessage([4, 2], 'a\u00e9');
  assert.equal(event.length, 8 + 44 + 4);
  assert.deepEqual([...event.subarray(0, 20)], [48, 0, 0, 0, 2, 0, 0, 0, 4, 0, 0, 0, 2, 0, 0, 0, 0, 0, 0, 0]);
  assert.deepEqual([...event.subarray(-8)], [2, 0, 0, 0, 97, 0, 0xe9, 0]);
  assert.equal(new DataView(eventMessage([1, 2]).buffer).getInt32(48, true), -1);
});
