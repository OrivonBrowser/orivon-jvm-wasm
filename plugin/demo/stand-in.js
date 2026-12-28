// SPDX-License-Identifier: MIT
// Java's half of INTERFACES J2 in a page, for the demo and the tests: a stream shaped as `child.stdio[3]` is, commands
// and pixels out of it, the page's messages into `received`. It writes the protocol by itself, not with the runtime's
// own code, so that a mistake there is not repeated here.

export const OPS = { CREATE: 1, BOUNDS: 2, SHOW: 3, TITLE: 4, DISPOSE: 5, FRONT: 6, BACK: 7, ACTIVE: 8, STATE: 9, RESIZABLE: 10, LIMITS: 11, ON_TOP: 12, CURSOR: 13, BEEP: 14, CLIPBOARD: 15, OPACITY: 16, BLOCKED: 17, TEXT_INPUT: 18 };

export function commandBytes(op, window = 0, a = 0, b = 0, c = 0, d = 0, text = null) {
  const units = text === null ? -1 : text.length;
  const bytes = new Uint8Array(36 + Math.max(units, 0) * 2);
  const view = new DataView(bytes.buffer);
  [28 + Math.max(units, 0) * 2, 17, op, window, a, b, c, d, units].forEach((v, i) => view.setInt32(i * 4, v, true));
  for (let i = 0; i < units; i++) view.setUint16(36 + i * 2, text.charCodeAt(i), true);
  return bytes;
}

/** `rgba`: w * h * 4 bytes, the changed rectangle's rows without a gap. */
export function pixelBytes(window, width, height, x, y, w, h, rgba) {
  const bytes = new Uint8Array(36 + w * h * 4);
  const view = new DataView(bytes.buffer);
  [28 + w * h * 4, 18, window, width, height, x, y, w, h].forEach((v, i) => view.setInt32(i * 4, v, true));
  bytes.set(rgba.subarray(0, w * h * 4), 36);
  return bytes;
}

export function createStandIn() {
  const listeners = {};
  let buffered = new Uint8Array(0);
  const standIn = {
    received: [], // {type: 'screen'|'event'|'presented', ...}
    ended: false,
    destroyed: false,
    /** Cuts what is sent into pieces of this many bytes (0: whole). */
    chunk: 0,
    onMessage: null,
    stream: {
      on(name, fn) {
        (listeners[name] ??= []).push(fn);
        return this;
      },
      removeListener(name, fn) {
        listeners[name] = (listeners[name] ?? []).filter((each) => each !== fn);
        return this;
      },
      write(bytes) {
        const joined = new Uint8Array(buffered.length + bytes.length);
        joined.set(buffered);
        joined.set(bytes, buffered.length);
        buffered = joined;
        read();
        return true;
      },
      end() {
        standIn.ended = true;
      },
      destroy() {
        standIn.destroyed = true;
      },
    },
    emit(name, value) {
      for (const fn of listeners[name] ?? []) fn(value);
    },
    send(bytes) {
      const size = standIn.chunk || bytes.length;
      for (let at = 0; at < bytes.length; at += size) standIn.emit('data', bytes.subarray(at, at + size));
    },
    command(...args) {
      standIn.send(commandBytes(...args));
    },
    pixels(...args) {
      standIn.send(pixelBytes(...args));
    },
  };

  function read() {
    while (buffered.length >= 8) {
      const view = new DataView(buffered.buffer, buffered.byteOffset, buffered.byteLength);
      const length = view.getUint32(0, true);
      if (buffered.length < 8 + length) return;
      const type = view.getUint32(4, true);
      const at = (i) => view.getInt32(8 + i * 4, true);
      let message;
      if (type === 1) message = { type: 'screen', width: at(0), height: at(1), scale: at(2) };
      else if (type === 3) message = { type: 'presented', window: at(0) };
      else if (type === 2) {
        const data = Array.from({ length: 10 }, (_, i) => at(i));
        const units = at(10);
        let text = null;
        if (units >= 0) {
          text = '';
          for (let i = 0; i < units; i++) text += String.fromCharCode(view.getUint16(8 + 44 + i * 2, true));
        }
        message = { type: 'event', data, text };
      } else throw new Error(`the page sent type ${type}`);
      buffered = buffered.slice(8 + length);
      standIn.received.push(message);
      standIn.onMessage?.(message);
    }
  }
  return standIn;
}
