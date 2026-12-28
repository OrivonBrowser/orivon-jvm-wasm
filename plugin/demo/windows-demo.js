// SPDX-License-Identifier: MIT
// windows.js driven by the stand-in: a small "program" that draws, takes typing and opens a dialog. `?single` shows its
// main window filling the page.
import { showWindows } from '../runtime/windows.js';
import { createStandIn, OPS } from './stand-in.js';

const java = createStandIn();
const windows = new Map(); // id -> {width, height, title, text, lines, dialog, state}
const INSET = { top: 28, side: 4 };
let next = 1;

function open(title, x, y, width, height, kind, owner = 0) {
  const id = next++;
  windows.set(id, { width, height, title, text: '', strokes: [], kind, owner, state: 0, busy: false, dirty: true });
  java.command(OPS.CREATE, id, kind, owner);
  java.command(OPS.TITLE, id, 0, 0, 0, 0, title);
  java.command(OPS.RESIZABLE, id, kind === 1 ? 1 : 0);
  java.command(OPS.LIMITS, id, 240, 160, 4000, 3000);
  java.command(OPS.BOUNDS, id, x, y, width, height);
  java.command(OPS.SHOW, id, 1);
  java.command(OPS.ACTIVE, id, 1);
  draw(id);
  return id;
}

function close(id) {
  java.command(OPS.DISPOSE, id);
  windows.delete(id);
}

function button(g, w) {
  return w.kind === 1 ? { x: 16, y: INSET.top + 12, w: 150, h: 30, text: 'Open a dialog' } : { x: 16, y: w.height - 46, w: 90, h: 30, text: 'OK' };
}

function draw(id) {
  const w = windows.get(id);
  if (!w) return;
  if (w.busy) return void (w.dirty = true);
  const canvas = new OffscreenCanvas(w.width, w.height);
  const g = canvas.getContext('2d', { willReadFrequently: true });
  g.fillStyle = '#f4f4f5';
  g.fillRect(0, 0, w.width, w.height);
  g.font = '14px system-ui, sans-serif';
  g.textBaseline = 'middle';
  const b = button(g, w);
  g.fillStyle = '#dbe4f0';
  g.fillRect(b.x, b.y, b.w, b.h);
  g.fillStyle = '#18181b';
  g.fillText(b.text, b.x + 12, b.y + b.h / 2);
  if (w.kind === 1) {
    g.fillStyle = '#fff';
    g.fillRect(16, 82, w.width - 32, 28);
    g.fillStyle = '#18181b';
    g.fillText(w.text || 'Type here; drag below to draw', 22, 96);
    g.strokeStyle = '#2563eb';
    g.lineWidth = 3;
    for (const stroke of w.strokes) {
      g.beginPath();
      stroke.forEach(([x, y], i) => (i ? g.lineTo(x, y) : g.moveTo(x, y)));
      g.stroke();
    }
  } else g.fillText('A modal dialog.', 16, INSET.top + 24);
  w.busy = true;
  w.dirty = false;
  java.pixels(id, w.width, w.height, 0, 0, w.width, w.height, new Uint8Array(g.getImageData(0, 0, w.width, w.height).data.buffer));
}

let stroke = null;

function event([kind, id, a, b, c, d, e, f, g], text) {
  const w = windows.get(id);
  if (kind === 8) return;
  if (!w) return;
  const dialog = [...windows].find(([, other]) => other.owner === id);
  if (kind === 1) {
    const [type, x, y] = [a, c, d];
    const at = button(null, w);
    const on = x >= at.x && x < at.x + at.w && y >= at.y && y < at.y + at.h;
    if (type === 501 && dialog) return void java.command(OPS.FRONT, dialog[0]);
    if (type === 501) {
      java.command(OPS.FRONT, id);
      java.command(OPS.ACTIVE, id, 1);
      if (on) {
        if (w.kind === 1) {
          const child = open('A dialog', 120, 140, 280, 160, 2, id);
          java.command(OPS.BLOCKED, id, 1);
          java.command(OPS.ACTIVE, id, 0);
          java.command(OPS.ACTIVE, child, 1);
        } else dismiss(id);
      } else if (w.kind === 1) w.strokes.push((stroke = [[x, y]]));
    } else if (type === 506 && stroke) {
      stroke.push([x, y]);
      draw(id);
    } else if (type === 502) stroke = null;
    else if (type === 503) java.command(OPS.CURSOR, 0, on ? 12 : y >= 82 && y < 110 ? 2 : 0);
  } else if (kind === 3 && a === 401 && b === 8) {
    w.text = w.text.slice(0, -1);
    draw(id);
  } else if (kind === 4 && !dialog) {
    w.text += text.replace(/[^\x20-\uffff]/g, '');
    draw(id);
  } else if (kind === 5) w.kind === 2 ? dismiss(id) : close(id);
  else if (kind === 6) {
    Object.assign(w, { width: c, height: d });
    draw(id);
  } else if (kind === 7) {
    w.state = a;
    java.command(OPS.STATE, id, a);
    if (a & 6) {
      w.normal ??= [w.x, w.y, w.width, w.height];
      Object.assign(w, { width: innerWidth, height: innerHeight });
      java.command(OPS.BOUNDS, id, 0, 0, innerWidth, innerHeight);
    } else if (w.normal) {
      Object.assign(w, { width: w.normal[2] ?? 420, height: w.normal[3] ?? 300 });
      w.normal = null;
      java.command(OPS.BOUNDS, id, 60, 60, w.width, w.height);
    }
    draw(id);
  }
}

function dismiss(id) {
  const owner = windows.get(id).owner;
  close(id);
  java.command(OPS.BLOCKED, owner, 0);
  java.command(OPS.ACTIVE, owner, 1);
}

java.onMessage = (message) => {
  if (message.type === 'presented') {
    const w = windows.get(message.window);
    if (!w) return;
    w.busy = false;
    if (w.dirty) draw(message.window);
  } else if (message.type === 'event') queueMicrotask(() => event(message.data, message.text));
};

showWindows(java.stream, document.getElementById('screen'), { single: new URLSearchParams(location.search).has('single') });
open('Java in a page', 60, 60, 420, 300, 1);
