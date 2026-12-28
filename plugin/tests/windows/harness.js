// SPDX-License-Identifier: MIT
import { showWindows } from '../../runtime/windows.js';
import { createStandIn, OPS } from '../../demo/stand-in.js';

const violations = [];
document.addEventListener('securitypolicyviolation', (e) => violations.push(e.violatedDirective));

window.T = {
  OPS,
  violations,
  start(options = {}) {
    const java = createStandIn();
    const errors = [], events = [];
    const shown = showWindows(java.stream, document.getElementById('screen'), options);
    shown.on('error', (error) => errors.push(error.message));
    for (const name of ['close', 'window', 'title', 'clipboard', 'beep']) shown.on(name, (value) => events.push([name, value?.title ?? value ?? null]));
    Object.assign(window.T, { java, shown, errors, events });
  },
  /** The stream of a program that runs outside the page: `window.toJava` takes what the page writes. */
  bridge(options = {}) {
    const listeners = {};
    const stream = {
      on: (name, fn) => void (listeners[name] ??= []).push(fn),
      removeListener: (name, fn) => void (listeners[name] = (listeners[name] ?? []).filter((each) => each !== fn)),
      write: (bytes) => (window.toJava(btoa(String.fromCharCode(...bytes))), true),
      end() {},
      destroy() {},
    };
    T.fromJava = (b64) => (listeners.data ?? []).forEach((fn) => fn(Uint8Array.from(atob(b64), (c) => c.charCodeAt(0))));
    T.javaEnded = () => (listeners.end ?? []).forEach((fn) => fn());
    T.shown = showWindows(stream, document.getElementById('screen'), options);
    T.errors = [];
    T.shown.on('error', (error) => T.errors.push(error.message));
    T.closed = false;
    T.shown.on('close', () => (T.closed = true));
  },
};
