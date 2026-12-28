// SPDX-License-Identifier: MIT
// INTERFACES J2 as the page speaks it: little endian, `u32 length` (of what follows the first 8 bytes), `u32 type`, payload.
// Nothing here touches the DOM, so that it can be tested by itself.

export const SCREEN = 1, EVENT = 2, PRESENTED = 3, COMMAND = 17, PIXELS = 18;

/** The numbers of WasmDisplay.java: `op` of a COMMAND, and the first number of an EVENT. */
export const OP = Object.freeze({
  CREATE: 1, BOUNDS: 2, SHOW: 3, TITLE: 4, DISPOSE: 5, FRONT: 6, BACK: 7, ACTIVE: 8, STATE: 9,
  RESIZABLE: 10, LIMITS: 11, ON_TOP: 12, CURSOR: 13, BEEP: 14, CLIPBOARD: 15, OPACITY: 16, BLOCKED: 17, TEXT_INPUT: 18,
});
export const KIND = Object.freeze({
  MOUSE: 1, WHEEL: 2, KEY: 3, TYPED: 4, CLOSE: 5, RESHAPE: 6, SET_STATE: 7, SCREEN: 8, PASTE: 9, FRAME: 10, LOST: 11,
});
export const EVENT_LENGTH = 10;
/** JavaFX's windows are numbered above this, AWT's below. */
export const JAVAFX_WINDOWS = 1 << 20;

export const MAX_SIDE = 16384;
const MAX_UNITS = 1 << 24; // of one text: 16 Mi UTF-16 units
const MAX_SKIPPED = 1 << 28; // of a message of an unknown type; more is a stream that is not this protocol
const PIXELS_HEAD = 28; // window, width, height, x, y, w, h

export class ProtocolError extends Error {
  constructor(message) {
    super(message);
    this.name = 'ProtocolError';
  }
}

const utf16 = new TextDecoder('utf-16le', { ignoreBOM: true });

/**
 * Takes a stream apart, in pieces of any size. Every byte of it is copied once: pixels straight into the buffer that
 * `pixelBuffer` gives for them.
 *
 * sink: command({op, window, a, b, c, d, text}), pixelBuffer(info) -> Uint8Array of info.w * info.h * 4,
 * pixels(info, buffer). `info` is {window, width, height, x, y, w, h}. A broken rule throws ProtocolError, and the
 * reader stays broken.
 */
export function createReader(sink) {
  const head = new Uint8Array(8 + PIXELS_HEAD);
  const headView = new DataView(head.buffer);
  let have = 0; // of the current part
  let need = 8;
  let into = head; // where the current part goes; null while skipping
  let base = 0; // the current part's place in `into`
  let part = 'header';
  let length = 0, type = 0, info = null;
  let broken = null;

  function fail(message) {
    broken = new ProtocolError(message);
    throw broken;
  }

  function expect(name, count, buffer, at = 0) {
    part = name;
    need = count;
    have = 0;
    into = buffer;
    base = at;
  }

  function header() {
    length = headView.getUint32(0, true);
    type = headView.getUint32(4, true);
    if (type === PIXELS) {
      if (length < PIXELS_HEAD) fail(`PIXELS of ${length} bytes has no place for its ${PIXELS_HEAD} bytes of header`);
      expect('pixelsHead', PIXELS_HEAD, head, 8);
    } else if (type === COMMAND) {
      if (length < 28 || length > 28 + MAX_UNITS * 2) fail(`COMMAND of ${length} bytes`);
      expect('command', length, new Uint8Array(length));
    } else {
      if (length > MAX_SKIPPED) fail(`message of type ${type} says it is ${length} bytes long`);
      if (length === 0) expect('header', 8, head);
      else expect('skip', length, null);
    }
  }

  function command(body) {
    const view = new DataView(body.buffer, body.byteOffset, body.byteLength);
    const units = view.getInt32(24, true);
    if (units < -1 || length !== 28 + Math.max(units, 0) * 2) fail(`COMMAND of ${length} bytes with a text of ${units} units`);
    const text = units < 0 ? null : utf16.decode(body.subarray(28));
    sink.command({
      op: view.getInt32(0, true), window: view.getInt32(4, true), a: view.getInt32(8, true), b: view.getInt32(12, true),
      c: view.getInt32(16, true), d: view.getInt32(20, true), text,
    });
  }

  function pixelsHead() {
    const at = (i) => headView.getInt32(8 + i * 4, true);
    info = { window: at(0), width: at(1), height: at(2), x: at(3), y: at(4), w: at(5), h: at(6) };
    const { width, height, x, y, w, h } = info;
    const fits = width >= 1 && height >= 1 && width <= MAX_SIDE && height <= MAX_SIDE && x >= 0 && y >= 0 && w >= 1 && h >= 1 && x + w <= width && y + h <= height;
    if (!fits) fail(`PIXELS of a rectangle ${x},${y} ${w}x${h} in a window of ${width}x${height}`);
    if (length !== PIXELS_HEAD + w * h * 4) fail(`PIXELS of ${length} bytes for a rectangle of ${w}x${h}`);
    const buffer = sink.pixelBuffer(info);
    if (buffer.byteLength !== w * h * 4) throw new Error('pixelBuffer gave a buffer of the wrong size');
    expect('pixels', w * h * 4, buffer);
  }

  function complete() {
    const done = part, buffer = into;
    expect('header', 8, head);
    if (done === 'header') header();
    else if (done === 'command') command(buffer);
    else if (done === 'pixelsHead') pixelsHead();
    else if (done === 'pixels') sink.pixels(info, buffer);
  }

  return {
    push(chunk) {
      if (broken) throw broken;
      let offset = 0;
      while (offset < chunk.length) {
        const n = Math.min(need - have, chunk.length - offset);
        if (into) {
          if (offset === 0 && n === chunk.length) into.set(chunk, base + have);
          else into.set(chunk.subarray(offset, offset + n), base + have);
        }
        have += n;
        offset += n;
        if (have === need) complete();
      }
    },
    /** The stream has ended: between two messages, or it is cut off. */
    end() {
      if (broken) throw broken;
      if (part !== 'header' || have !== 0) fail('the stream ended in the middle of a message');
    },
  };
}

function message(type, size) {
  const bytes = new Uint8Array(8 + size);
  const view = new DataView(bytes.buffer);
  view.setUint32(0, size, true);
  view.setUint32(4, type, true);
  return { bytes, view };
}

/** `scale`: device pixels to a CSS pixel, times 100. */
export function screenMessage(width, height, scale = 100) {
  const { bytes, view } = message(SCREEN, 12);
  view.setInt32(8, width, true);
  view.setInt32(12, height, true);
  view.setInt32(16, scale, true);
  return bytes;
}

export function presentedMessage(window) {
  const { bytes, view } = message(PRESENTED, 4);
  view.setInt32(8, window, true);
  return bytes;
}

/** `data` is up to EVENT_LENGTH numbers, the kind and the window first; `text` is a string or null. */
export function eventMessage(data, text = null) {
  const units = text === null ? -1 : text.length;
  const { bytes, view } = message(EVENT, EVENT_LENGTH * 4 + 4 + Math.max(units, 0) * 2);
  for (let i = 0; i < EVENT_LENGTH; i++) view.setInt32(8 + i * 4, data[i] ?? 0, true);
  view.setInt32(8 + EVENT_LENGTH * 4, units, true);
  for (let i = 0; i < units; i++) view.setUint16(8 + EVENT_LENGTH * 4 + 4 + i * 2, text.charCodeAt(i), true);
  return bytes;
}
