// SPDX-License-Identifier: MIT
// The page's half of Java's windows (INTERFACES J2): a canvas and a frame for each window, the user's input back to Java.
// Java decides what is active and where a window is; this side keeps their order and draws.

import { createReader, eventMessage, presentedMessage, screenMessage, KIND, OP, JAVAFX_WINDOWS } from './windows-wire.js';
import { VK, MOD, LOCATION, CHAR_UNDEFINED, keyChar, keyCode, keyLocation, keyModifiers, typedText } from './windows-keys.js';
import { CSS, CURSOR_NAMES } from './windows-style.js';

const DECORATED = { top: 28, left: 4, bottom: 4, right: 4 };
const NONE = { top: 0, left: 0, bottom: 0, right: 0 };
const ICONIFIED = 1, MAXIMIZED = 6;
const FRAME_KIND = 1;
const CURSOR_PICTURE = 16; // of OP.CURSOR: the text is the picture's address
const CLICKED_AFTER_MS = 500, CLICK_SLACK = 5, LONG_PRESS_MS = 500, TOUCH_SLACK = 10;
const PRESSED = 501, RELEASED = 502, MOVED = 503, ENTERED = 504, EXITED = 505, DRAGGED = 506;
const KEY_PRESSED = 401, KEY_RELEASED = 402;
/** How often the page puts the one window back to the element's size before it lets the program have its way. */
const FILL_TRIES = 3;
/** How long keys wait for the window that Java makes active next. */
const ACTIVATION_MS = 1000;
const MAX_SCALE = 400;

const BUTTONS = [1, 2, 3, 4, 5]; // DOM button 0, 1, 2 -> Java's left, middle, right; 3, 4 -> back, forward
const BIT_OF = [1, 4, 2, 8, 16]; // ... and their bit in `buttons`
const JAVA_BIT_OF = [MOD.BUTTON1, MOD.BUTTON2, MOD.BUTTON3, MOD.BUTTON4, MOD.BUTTON5];
const BARE_KIND = 3; // a window of JavaFX's that may be see-through: a popup with its shadow
const SEEN_ALPHA = 128; // a fainter place of one is the window's below it

function element(name, className, attributes = {}) {
  const node = document.createElement(name);
  if (className) node.className = className;
  for (const [key, value] of Object.entries(attributes)) node.setAttribute(key, value);
  return node;
}

/**
 * Shows the windows of a Java program in `host`.
 * stream: the two-way stream of Node that Java has as descriptor 3 (`child.stdio[3]`).
 * options.single: the program's main window fills `host` with no frame.
 * options.scale: how many pixels Java is asked to draw for one CSS pixel (as many as the screen has).
 * options.commandIsControl: on a Mac, Command is Control for copy, paste and the like (true on a Mac).
 * options.clipboard: what copied text is written to (navigator.clipboard).
 * Events of on(): 'error' (Error), 'close' (the stream ended), 'window' (a new one), 'title', 'clipboard' (text), 'beep'.
 */
export function showWindows(stream, host, options = {}) {
  const commandIsControl = options.commandIsControl ?? /mac|iphone|ipad/i.test(navigator.platform);
  const listeners = new Map();
  const windows = new Map(); // by id
  let order = []; // ids, bottom to top
  const controller = new AbortController();
  const signal = controller.signal;
  let closed = false;

  // ---- the elements ----

  const root = element('div', 'orv-windows', { 'data-cursor': 'default' });
  const input = element('textarea', 'orv-input', {
    autocapitalize: 'off', autocomplete: 'off', autocorrect: 'off', spellcheck: 'false', inputmode: 'none', 'aria-label': 'Java window',
  });
  const bar = element('div', 'orv-bar', { role: 'toolbar', 'aria-label': 'Minimised windows' });
  const keyboardButton = element('button', 'orv-keyboard', { type: 'button', 'aria-label': 'Keyboard' });
  keyboardButton.textContent = '\u2328';
  const problem = element('div', 'orv-error', { role: 'alert' });
  bar.hidden = keyboardButton.hidden = problem.hidden = true;
  root.append(input, bar, keyboardButton, problem);
  if (getComputedStyle(host).position === 'static') host.style.position = 'relative';
  host.append(root);
  const styleRoot = root.getRootNode();
  const sheet = new CSSStyleSheet();
  sheet.replaceSync(CSS);
  styleRoot.adoptedStyleSheets = [...styleRoot.adoptedStyleSheets, sheet];

  function emit(name, value) {
    for (const fn of listeners.get(name) ?? []) {
      try {
        fn(value);
      } catch (error) {
        reportError(error);
      }
    }
  }

  // ---- to Java ----

  let locks = 0; // the keys that lock (seeLocks)
  let congested = false;
  let heldMove = null; // the newest mouse move while Java does not read
  let writable = true;

  function write(bytes) {
    if (!writable || closed) return;
    if (stream.write(bytes) === false) congested = true;
  }

  function flushMove() {
    if (!heldMove) return;
    const bytes = heldMove;
    heldMove = null;
    write(bytes);
  }

  function send(data, text = null) {
    flushMove();
    write(eventMessage(data, text));
  }

  let screen = { width: 0, height: 0, scale: 100 };

  function measure() {
    const width = root.clientWidth || 800, height = root.clientHeight || 600;
    // Never under one to one: letters drawn smaller than that cannot be read.
    const scale = Math.min(Math.max(Math.round((options.scale ?? devicePixelRatio) * 100), 100), MAX_SCALE);
    return { width: Math.min(Math.max(width, 1), 32767), height: Math.min(Math.max(height, 1), 32767), scale };
  }

  /**
   * How many pixels of a picture lie on one CSS pixel. Java draws a window at the scale the page named or one to one, and a
   * picture can be older than the window's size or the page's last word: the ratio that fits exactly is taken, else the last.
   */
  function ratioOf(win, width, height) {
    const fits = (r) => Math.abs(width - win.width * r) <= 1 && Math.abs(height - win.height * r) <= 1;
    return [win.ratio, screen.scale / 100, 1].find(fits) ?? win.ratio;
  }

  // ---- windows ----

  let primary = null; // the one that fills the element (options.single)
  let fillTries = 0;
  const lastActive = [null, null]; // by toolkit: AWT, JavaFX
  let keyWindow = null; // the window Java last made active
  let heldKeys = null; // what is typed while Java changes that window: functions of the window it turns out to be
  let heldTimer = 0;
  const group = (id) => (id > JAVAFX_WINDOWS ? 1 : 0);
  const insets = (win) => (win.kind === FRAME_KIND || win.kind === 2 ? DECORATED : NONE);
  const shown = (win) => win.visible && !(win.state & ICONIFIED);

  function createWindow(id, kind, owner) {
    if (windows.has(id)) dispose(id);
    const decorated = kind === FRAME_KIND || kind === 2;
    const node = element('div', 'orv-window orv-blank', { role: kind === 2 ? 'dialog' : 'group', 'data-window': id });
    const canvas = element('canvas', 'orv-canvas');
    canvas.width = canvas.height = 0;
    node.classList.add(decorated ? 'orv-framed' : kind === 3 ? 'orv-bare' : 'orv-plain');
    node.hidden = true;
    node.append(canvas);
    const win = {
      id, kind, owner, x: 0, y: 0, width: 1, height: 1, visible: false, title: '', state: 0, resizable: false,
      limits: null, onTop: false, opacity: 1, blocked: false, active: false, node, canvas, context: null, image: null, name: null, ratio: 1,
    };
    if (decorated) win.name = addFrame(win);
    node.addEventListener('pointerleave', (event) => { if (pressed || windowUnder(event).win !== win) hover(null, win, event); }, { signal });
    windows.set(id, win);
    order.push(id);
    root.append(node);
    layout(win);
    restack();
    emit('window', describe(win));
    return win;
  }

  function addFrame(win) {
    const frame = element('div', 'orv-frame');
    const title = element('div', 'orv-title');
    const name = element('span', 'orv-name');
    title.append(name);
    for (const [kind, label, symbol] of [['min', 'Minimise', '\u2013'], ['max', 'Maximise', '\u25a1'], ['close', 'Close', '\u00d7']]) {
      const button = element('button', `orv-button orv-${kind}`, { type: 'button', 'aria-label': label });
      button.textContent = symbol;
      button.addEventListener('click', () => titleButton(win, kind), { signal });
      title.append(button);
    }
    frame.append(title);
    for (const edge of ['n', 's', 'e', 'w', 'nw', 'ne', 'sw', 'se']) frame.append(element('div', 'orv-edge', { 'data-edge': edge }));
    win.node.append(frame);
    return name;
  }

  function titleButton(win, kind) {
    send([KIND.FRAME, win.id]);
    if (kind === 'close') send([KIND.CLOSE, win.id]);
    else if (kind === 'min') send([KIND.SET_STATE, win.id, win.state | ICONIFIED]);
    else send([KIND.SET_STATE, win.id, (win.state & MAXIMIZED) === MAXIMIZED ? win.state & ~MAXIMIZED : win.state | MAXIMIZED]);
    focusInput();
  }

  function dispose(id) {
    const win = windows.get(id);
    if (!win) return;
    windows.delete(id);
    order = order.filter((other) => other !== id);
    win.node.remove();
    if (pressed?.win === win) pressed = null;
    if (hovered === win) hovered = null;
    if (drag?.win === win) drag = null;
    if (keyWindow === win) keyWindow = null;
    for (let i = 0; i < 2; i++) if (lastActive[i] === win) lastActive[i] = null;
    if (primary === win) primary = null;
    choosePrimary();
    restack();
    taskbar();
  }

  function layout(win) {
    const single = win === primary;
    const edge = insets(win);
    win.node.classList.toggle('orv-single', single);
    win.node.classList.toggle('orv-fixed', !win.resizable);
    // A maximised window keeps its button, which puts it back, and loses the edges.
    win.node.classList.toggle('orv-maximized', (win.state & MAXIMIZED) === MAXIMIZED);
    const style = win.node.style;
    style.left = `${single ? -edge.left : win.x}px`;
    style.top = `${single ? -edge.top : win.y}px`;
    style.width = `${win.width}px`;
    style.height = `${win.height}px`;
    win.node.hidden = !shown(win);
  }

  function choosePrimary() {
    if (!options.single) return;
    const candidate = (win) => win.visible && !win.owner && (win.kind === FRAME_KIND || win.kind === 0);
    let next = primary && candidate(primary) ? primary : null;
    if (!next || next.kind !== FRAME_KIND) {
      const all = order.map((id) => windows.get(id)).filter(candidate);
      next = all.find((win) => win.kind === FRAME_KIND) ?? next ?? all[0] ?? null;
    }
    if (next === primary) return;
    const before = primary;
    primary = next;
    fillTries = 0;
    if (before && windows.has(before.id)) layout(before);
    if (primary) {
      layout(primary);
      fill();
    }
    restack();
  }

  /** Tells Java to give the one window the element's size, its frame outside. */
  function fill() {
    const win = primary;
    if (!win) return;
    const edge = insets(win);
    const to = [-edge.left, -edge.top, screen.width + edge.left + edge.right, screen.height + edge.top + edge.bottom];
    if (win.x === to[0] && win.y === to[1] && win.width === to[2] && win.height === to[3]) return;
    if (fillTries >= FILL_TRIES) return; // the program insists on its own size
    fillTries++;
    reshape(win, ...to);
  }

  /** What the user does to a window: shown at once, and told to Java. */
  function reshape(win, x, y, width, height) {
    Object.assign(win, { x, y, width, height });
    layout(win);
    send([KIND.RESHAPE, win.id, x, y, width, height]);
  }

  function ownedBy(win, other) {
    for (let w = win, steps = 0; w && steps < 64; w = windows.get(w.owner), steps++) if (w === other) return true;
    return false;
  }

  /** FRONT and BACK move a window with what it owns, which stays above it. */
  function move(win, toFront) {
    const moved = order.filter((id) => ownedBy(windows.get(id), win));
    const rest = order.filter((id) => !moved.includes(id));
    order = toFront ? [...rest, ...moved] : [...moved, ...rest];
    restack();
  }

  function restack() {
    // What a window on top owns is on top with it.
    const onTop = (win) => {
      for (let w = win, steps = 0; w && steps < 64; w = windows.get(w.owner), steps++) if (w.onTop) return true;
      return false;
    };
    const rank = (win) => (win === primary ? 0 : onTop(win) ? 2 : 1);
    const sorted = order.map((id) => windows.get(id)).sort((a, b) => rank(a) - rank(b));
    // z-index, not the DOM's order: moving an element would take its focus and the pointer's capture.
    sorted.forEach((win, i) => (win.node.style.zIndex = String(i + 1)));
  }

  function taskbar() {
    const minimised = [...windows.values()].filter((win) => win.visible && win.state & ICONIFIED);
    bar.replaceChildren(
      ...minimised.map((win) => {
        const button = element('button', 'orv-task', { type: 'button', 'aria-label': `Restore ${win.title || 'window'}` });
        button.textContent = win.title || 'Window';
        button.addEventListener('click', () => {
          send([KIND.SET_STATE, win.id, win.state & ~ICONIFIED]);
          focusInput();
        }, { signal });
        return button;
      }),
    );
    bar.hidden = minimised.length === 0;
  }

  function setTitle(win, title) {
    win.title = title;
    if (win.name) win.name.textContent = title;
    win.node.setAttribute('aria-label', title || 'Window');
    if (win === keyWindow) input.setAttribute('aria-label', title || 'Java window');
    if (win.state & ICONIFIED) taskbar();
    emit('title', describe(win));
  }

  function setActive(win, active) {
    win.active = active;
    win.node.classList.toggle('orv-active', active);
    if (!active) {
      if (keyWindow !== win) return;
      holdKeys();
      keyWindow = null;
      return;
    }
    const mine = group(win.id), other = lastActive[1 - mine];
    lastActive[mine] = win;
    // Two toolkits in one program do not know of each other.
    if (other?.active) send([KIND.LOST, other.id]);
    if (keyWindow !== win) releaseKeys();
    keyWindow = win;
    giveKeys();
    input.setAttribute('aria-label', win.title || 'Java window');
    // Never taken from another part of the page.
    const at = focused();
    if (at === document.body || root.contains(at) || at === null) focusInput();
  }

  /**
   * From a press in another window, and from the old window's end, until Java has made the next one active: what is typed
   * in between is for that one, and would go to the old one or to none.
   */
  function holdKeys() {
    heldKeys ??= [];
    clearTimeout(heldTimer);
    heldTimer = setTimeout(giveKeys, ACTIVATION_MS);
  }

  function giveKeys() {
    clearTimeout(heldTimer);
    const held = heldKeys ?? [];
    heldKeys = null;
    if (keyWindow) for (const give of held) give(keyWindow);
  }

  /** `give` is called with the window that has the keyboard: now, or once Java has said which. */
  function toKeyWindow(give) {
    if (heldKeys) heldKeys.push(give);
    else if (keyWindow) give(keyWindow);
  }

  // In a shadow tree the document's own answer is the tree's host.
  const focused = () => styleRoot.activeElement ?? document.activeElement;

  function focusInput() {
    input.focus({ preventScroll: true });
  }

  // ---- commands of Java ----

  let audio = null;

  function beep() {
    emit('beep');
    try {
      audio ??= new AudioContext();
      const tone = audio.createOscillator(), gain = audio.createGain();
      gain.gain.value = 0.08;
      tone.frequency.value = 660;
      tone.connect(gain).connect(audio.destination);
      tone.start();
      tone.stop(audio.currentTime + 0.12);
    } catch (error) {
      console.warn('orivon windows: no sound for a beep', error);
    }
  }

  let copied = null; // text the browser would not take yet

  function writeClipboard() {
    if (copied === null) return;
    const text = copied;
    copied = null;
    const clipboard = options.clipboard ?? navigator.clipboard;
    Promise.resolve()
      .then(() => clipboard.writeText(text))
      .catch((error) => {
        console.warn('orivon windows: the clipboard would not take the text yet', error);
        copied ??= text; // the next press of a key or button tries again
      });
  }

  const complained = new Set();

  function command({ op, window: id, a, b, c, d, text }) {
    if (op === OP.CREATE) return void createWindow(id, a, b);
    if (op === OP.CURSOR) {
      const own = a === CURSOR_PICTURE && /^data:image\/png;base64,[A-Za-z0-9+/=]+$/.test(text ?? '');
      if (own) root.style.setProperty('--orv-cursor', `url("${text}") ${b} ${c}, default`);
      return void (root.dataset.cursor = own ? 'own' : a === -1 ? 'none' : CURSOR_NAMES[a] ?? 'default');
    }
    if (op === OP.BEEP) return beep();
    if (op === OP.CLIPBOARD) {
      copied = text ?? '';
      emit('clipboard', copied);
      return writeClipboard();
    }
    if (op === OP.DISPOSE) return dispose(id);
    if (op === OP.TEXT_INPUT) return textInput(a !== 0);
    const win = windows.get(id);
    if (!win) {
      if (!complained.has(op)) console.warn(`orivon windows: command ${op} for window ${id}, which there is not`);
      return void complained.add(op);
    }
    switch (op) {
      case OP.BOUNDS:
        Object.assign(win, { x: a, y: b, width: Math.max(c, 0), height: Math.max(d, 0) });
        layout(win);
        if (win === primary) fill();
        break;
      case OP.SHOW:
        win.visible = a !== 0;
        layout(win);
        if (win.visible) move(win, true);
        else if (pressed?.win === win) pressed = null;
        choosePrimary();
        taskbar();
        break;
      case OP.TITLE:
        setTitle(win, text ?? '');
        break;
      case OP.FRONT:
        move(win, true);
        break;
      case OP.BACK:
        move(win, false);
        break;
      case OP.ACTIVE:
        setActive(win, a !== 0);
        break;
      case OP.STATE:
        win.state = a;
        layout(win);
        taskbar();
        break;
      case OP.RESIZABLE:
        win.resizable = a !== 0;
        layout(win);
        break;
      case OP.LIMITS:
        win.limits = { minWidth: a, minHeight: b, maxWidth: c, maxHeight: d };
        break;
      case OP.ON_TOP:
        win.onTop = a !== 0;
        restack();
        break;
      case OP.OPACITY:
        win.opacity = Math.min(Math.max(a, 0), 255) / 255;
        win.node.style.opacity = String(win.opacity);
        break;
      case OP.BLOCKED:
        win.blocked = a !== 0;
        win.node.classList.toggle('orv-blocked', win.blocked);
        win.node.toggleAttribute('data-blocked', win.blocked);
        break;
      default:
        if (!complained.has(op)) console.warn(`orivon windows: unknown command ${op}`);
        complained.add(op);
    }
  }

  // ---- pixels ----

  let spare = null; // where pixels of a window that is gone go
  const answered = new Set(); // windows whose picture was answered in this frame
  const presented = new Set(); // ... and those that sent another since
  let presentFrame = 0;

  /**
   * Java draws no faster than the page shows: one answer for each window a frame. The first is given at once, so that the
   * next picture is drawn and carried here while this one waits for the screen, and is there for the next frame.
   */
  function answer(id) {
    if (answered.has(id)) return void presented.add(id);
    answered.add(id);
    presentFrame ||= requestAnimationFrame(nextFrame);
    write(presentedMessage(id));
  }

  function nextFrame() {
    presentFrame = 0;
    flushMove();
    answered.clear();
    // Cleared first: the next picture may arrive while this one is being answered.
    const waiting = [...presented];
    presented.clear();
    for (const id of waiting) answer(id);
  }

  const sink = {
    command,
    pixelBuffer({ window: id, w, h }) {
      const win = windows.get(id);
      if (!win) {
        if (spare?.length !== w * h * 4) spare = new Uint8Array(w * h * 4);
        return spare;
      }
      // Kept: a new ImageData for every picture would be megabytes of garbage a frame.
      if (win.image?.width !== w || win.image.height !== h) win.image = new ImageData(w, h);
      return new Uint8Array(win.image.data.buffer);
    },
    pixels({ window: id, width, height, x, y }) {
      const win = windows.get(id);
      if (win) {
        const { canvas } = win;
        const ratio = ratioOf(win, width, height);
        if (canvas.width !== width || canvas.height !== height || ratio !== win.ratio) {
          if (canvas.width !== width || canvas.height !== height) {
            canvas.width = width;
            canvas.height = height;
          }
          win.ratio = ratio;
          canvas.style.width = `${width / ratio}px`;
          canvas.style.height = `${height / ratio}px`;
          sharpness(win);
        }
        // clear() asks a popup for a pixel at every move over it.
        win.context ??= canvas.getContext('2d', { willReadFrequently: win.kind === BARE_KIND });
        win.context.putImageData(win.image, x, y);
        win.node.classList.remove('orv-blank');
      }
      answer(id);
    },
  };

  const reader = createReader(sink);

  // ---- the mouse ----

  let pressed = null; // {win, button, pointer}: the window that has the buttons
  let hovered = null;
  let drag = null; // a window's frame being moved or resized
  let titlePress = null; // the last press of a title bar
  let click = { count: 0 };
  let middleAt = -1e9;

  const windowOf = (target) => (target instanceof Element ? windows.get(Number(target.closest('.orv-window')?.dataset.window)) : undefined);
  /** Where the user points: the window and the element, below what a popup leaves clear of itself. */
  function windowUnder(event) {
    if (![...windows.values()].some((win) => win.kind === BARE_KIND && win.visible)) return { win: windowOf(event.target), target: event.target };
    for (const target of root.getRootNode().elementsFromPoint(event.clientX, event.clientY)) {
      if (!root.contains(target)) continue;
      const win = windowOf(target);
      if (!win || win.kind !== BARE_KIND || !clear(win, event)) return { win, target };
    }
    return { win: undefined, target: root };
  }

  function clear(win, event) {
    if (!win.context || !win.canvas.width) return true;
    const [x, y] = place(win, event);
    return win.context.getImageData(Math.floor((x + 0.5) * win.ratio), Math.floor((y + 0.5) * win.ratio), 1, 1).data[3] < SEEN_ALPHA;
  }

  const inCanvas = (target) => target instanceof Element && !target.closest('.orv-frame');

  function place(win, event) {
    const box = win.node.getBoundingClientRect();
    // A transformed or zoomed host has a box in other units than the window's.
    const sx = box.width ? win.width / box.width : 1, sy = box.height ? win.height / box.height : 1;
    // A hair short of a whole pixel, as resampled touches report, is that pixel.
    return [Math.floor((event.clientX - box.left) * sx + 0.01), Math.floor((event.clientY - box.top) * sy + 0.01)];
  }

  /** The keys that lock, as the last event had them, for a program that asks: 1 capitals, 2 numbers, 4 scroll; 8: they are known. */
  function seeLocks(event) {
    if (event.getModifierState) locks = 8 | (event.getModifierState('CapsLock') ? 1 : 0) | (event.getModifierState('NumLock') ? 2 : 0) | (event.getModifierState('ScrollLock') ? 4 : 0);
  }
  for (const name of ['pointerdown', 'pointermove', 'keydown', 'keyup']) root.addEventListener(name, seeLocks, { signal, capture: true });

  function mouseModifiers(event, buttons = event.buttons) {
    return (event.shiftKey ? MOD.SHIFT : 0) | (event.ctrlKey ? MOD.CTRL : 0) | (event.metaKey ? MOD.META : 0)
      | (event.altKey ? MOD.ALT : 0) | BIT_OF.reduce((bits, bit, i) => (buttons & bit ? bits | JAVA_BIT_OF[i] : bits), 0);
  }

  function mouse(win, id, button, [x, y], modifiers, clicks = 0, popup = false) {
    const data = [KIND.MOUSE, win.id, id, button, x, y, modifiers, clicks, popup ? 1 : 0, locks];
    if ((id === MOVED || id === DRAGGED) && congested) return void (heldMove = eventMessage(data));
    send(data);
  }

  function hover(win, only, event) {
    if (only && hovered !== only) return;
    if (win === hovered) return;
    const before = hovered;
    hovered = win;
    const at = (w) => (event ? place(w, event) : [0, 0]);
    const modifiers = event ? mouseModifiers(event) : 0;
    if (before && windows.has(before.id)) mouse(before, EXITED, 0, at(before), modifiers);
    if (win) mouse(win, ENTERED, 0, at(win), modifiers);
  }

  const nearClick = (event) => Math.abs(event.clientX - click.x) <= CLICK_SLACK && Math.abs(event.clientY - click.y) <= CLICK_SLACK;
  function pressCount(win, button, event) {
    const again = click.win === win && click.button === button && nearClick(event) && event.timeStamp - click.at <= CLICKED_AFTER_MS;
    click = { win, button, x: event.clientX, y: event.clientY, at: event.timeStamp, count: again ? click.count + 1 : 1 };
    return click.count;
  }

  function mouseDown(win, button, event) {
    const macMenu = button === 1 && event.ctrlKey && commandIsControl;
    pressed ??= { win, button, pointer: event.pointerId };
    if (keyWindow && keyWindow !== win && insets(win) !== NONE && !win.blocked) holdKeys();
    mouse(pressed.win, PRESSED, button, place(pressed.win, event), mouseModifiers(event), pressCount(win, button, event), button === 3 || macMenu);
  }

  function mouseUp(button, event) {
    if (!pressed) return;
    const { win } = pressed;
    mouse(win, RELEASED, button, place(win, event), mouseModifiers(event), click.count);
    if (!event.buttons) pressed = null;
  }

  /** Buttons Java believes are down, whose release will never come. */
  function releaseButtons(event) {
    if (!pressed) return;
    const { win, button } = pressed;
    pressed = null;
    mouse(win, RELEASED, button, place(win, event), 0, click.count);
  }

  function frameDown(win, event, target) {
    if (event.button !== 0) return;
    if (event.pointerType !== 'mouse') event.preventDefault();
    focusInput();
    send([KIND.FRAME, win.id]);
    const edge = target.closest('.orv-edge')?.dataset.edge ?? '';
    // Two presses of the title bar maximise and restore. Told apart here: the capture below takes a `dblclick`
    // away from the title.
    const again = !edge && titlePress && titlePress.win === win && event.timeStamp - titlePress.at <= CLICKED_AFTER_MS
      && Math.abs(event.clientX - titlePress.x) <= CLICK_SLACK && Math.abs(event.clientY - titlePress.y) <= CLICK_SLACK;
    titlePress = edge || again ? null : { win, at: event.timeStamp, x: event.clientX, y: event.clientY };
    if (again && win.resizable) return titleButton(win, 'max');
    if (edge ? !win.resizable : (win.state & MAXIMIZED) === MAXIMIZED) return;
    drag = { win, edge, pointer: event.pointerId, fromX: event.clientX, fromY: event.clientY, start: { ...win }, pending: null, frame: 0 };
    try {
      root.setPointerCapture(event.pointerId);
    } catch {
      // A pointer that is already gone: the drag ends with its cancel.
    }
  }

  function dragged(event) {
    const { win, edge, start } = drag;
    const dx = Math.round(event.clientX - drag.fromX), dy = Math.round(event.clientY - drag.fromY);
    let { x, y, width, height } = start;
    if (!edge) {
      // Its title stays where it can be taken hold of.
      x = Math.min(Math.max(start.x + dx, 48 - width), screen.width - 48);
      y = Math.min(Math.max(start.y + dy, 0), Math.max(screen.height - 28, 0));
    } else {
      const limits = win.limits ?? { minWidth: 0, minHeight: 0, maxWidth: 32767, maxHeight: 32767 };
      const clamp = (v, min, max) => Math.min(Math.max(v, min), Math.max(max, min));
      if (edge.includes('e')) width = clamp(start.width + dx, Math.max(limits.minWidth, 80), limits.maxWidth);
      if (edge.includes('s')) height = clamp(start.height + dy, Math.max(limits.minHeight, 36), limits.maxHeight);
      if (edge.includes('w')) {
        width = clamp(start.width - dx, Math.max(limits.minWidth, 80), limits.maxWidth);
        x = start.x + start.width - width;
      }
      if (edge.includes('n')) {
        height = clamp(start.height - dy, Math.max(limits.minHeight, 36), limits.maxHeight);
        y = start.y + start.height - height;
      }
    }
    drag.pending = [x, y, width, height];
    drag.frame ||= requestAnimationFrame(applyDrag);
  }

  function applyDrag() {
    if (!drag) return;
    drag.frame = 0;
    if (drag.pending) reshape(drag.win, ...drag.pending);
    drag.pending = null;
  }

  function endDrag() {
    if (!drag) return;
    cancelAnimationFrame(drag.frame);
    applyDrag();
    drag = null;
  }

  // ---- touch: a tap is a click, a finger held still is the menu, two fingers scroll ----

  const touches = new Map(); // pointerId -> {win, x, y, startX, startY, state, timer, event}
  let panning = false;

  function touchPress(touch, event, button, popup) {
    mouse(touch.win, PRESSED, button, place(touch.win, event), mouseModifiers(event, button === 1 ? 1 : 2), pressCount(touch.win, button, event), popup);
  }

  function touchDown(win, event) {
    keyboardButton.hidden = false;
    const touch = { win, startX: event.clientX, startY: event.clientY, x: event.clientX, y: event.clientY, state: 'waiting', event };
    touches.set(event.pointerId, touch);
    if (touches.size > 1) {
      panning = true;
      for (const each of touches.values()) {
        clearTimeout(each.timer);
        if (each.state === 'dragging') mouse(each.win, RELEASED, 1, place(each.win, each.event), 0, click.count);
        each.state = 'panning';
      }
      return;
    }
    hover(win, null, event);
    mouse(win, MOVED, 0, place(win, event), 0);
    touch.timer = setTimeout(() => {
      touch.state = 'done';
      touchPress(touch, touch.event, 3, true);
      mouse(win, RELEASED, 3, place(win, touch.event), 0, click.count);
    }, LONG_PRESS_MS);
  }

  function touchMove(event) {
    const touch = touches.get(event.pointerId);
    if (!touch) return;
    const dx = event.clientX - touch.x, dy = event.clientY - touch.y;
    touch.x = event.clientX;
    touch.y = event.clientY;
    touch.event = event;
    if (touch.state === 'panning') return wheel(touch.win, place(touch.win, event), event, -dx / touches.size, -dy / touches.size, 0);
    const far = Math.hypot(event.clientX - touch.startX, event.clientY - touch.startY) > TOUCH_SLACK;
    if (touch.state === 'waiting' && far) {
      clearTimeout(touch.timer);
      touch.state = 'dragging';
      touchPress(touch, { ...pointAt(event), clientX: touch.startX, clientY: touch.startY }, 1, false);
    }
    if (touch.state === 'dragging') {
      // As a mouse's: the release at the end of a drag has a count of 0.
      if (!nearClick(event)) click = { count: 0 };
      mouse(touch.win, DRAGGED, 1, place(touch.win, event), MOD.BUTTON1);
    }
  }

  const pointAt = (e) => ({ timeStamp: e.timeStamp, buttons: 1, shiftKey: e.shiftKey, ctrlKey: e.ctrlKey, altKey: e.altKey, metaKey: e.metaKey });

  function touchEnd(event, cancelled) {
    const touch = touches.get(event.pointerId);
    if (!touch) return;
    touches.delete(event.pointerId);
    clearTimeout(touch.timer);
    if (touch.state === 'waiting' && !cancelled) {
      touchPress(touch, event, 1, false);
      mouse(touch.win, RELEASED, 1, place(touch.win, event), 0, click.count);
      // A field that has the focus already is not announced again when it is tapped. Until Java has said anything about
      // fields, the cursor says that there is text under the finger.
      const overText = root.dataset.cursor === 'text';
      if (textWanted === null || (textWanted && overText)) showKeyboard(overText);
    } else if (touch.state === 'dragging') {
      mouse(touch.win, RELEASED, 1, place(touch.win, event), 0, click.count);
    }
    if (!touches.size) {
      panning = false;
      hover(null);
    }
  }

  let textWanted = null; // whether a field that takes text has the focus; null until Java has said
  let touched = false; // the last pointer was a finger

  function textInput(wanted) {
    textWanted = wanted;
    // With a mouse there is no keyboard to show, and moving the focus would end what is being composed.
    if (touched && keyWindow) showKeyboard(wanted);
  }

  function showKeyboard(wanted) {
    input.setAttribute('inputmode', wanted ? 'text' : 'none');
    input.blur();
    focusInput();
  }

  // ---- the wheel ----

  const wheelRest = new Map(); // window id -> [x, y] notches not sent yet

  function wheel(win, at, event, dx, dy, mode) {
    const toNotches = (v) => (mode === 1 ? v / 3 : mode === 2 ? v : v / 100);
    // A mouse's notch is one event of 50 pixels or more, whatever the system's step.
    const notches = (v) => (mode === 0 && Math.abs(v) >= 50 ? Math.sign(v) * Math.max(1, Math.round(Math.abs(v) / 100)) : toNotches(v));
    const rest = wheelRest.get(win.id) ?? [0, 0];
    wheelRest.set(win.id, rest);
    [dx, dy].forEach((value, axis) => {
      if (!value) return;
      rest[axis] += notches(value);
      // AWT rounds every event away from zero to a whole notch; JavaFX scrolls by the fraction.
      const amount = group(win.id) ? rest[axis] : Math.trunc(rest[axis]);
      const hundredths = Math.round(amount * 100);
      if (!hundredths) return;
      rest[axis] -= amount;
      // Java's sideways scrolling is the wheel with Shift.
      send([KIND.WHEEL, win.id, at[0], at[1], mouseModifiers(event) | (axis === 0 ? MOD.SHIFT : 0), hundredths]);
    });
  }

  // ---- pointer events ----

  root.addEventListener('pointerdown', (event) => {
    writeClipboard();
    touched = event.pointerType === 'touch';
    if (event.target === keyboardButton) return event.preventDefault();
    const { win, target } = windowUnder(event);
    if (!win || event.target.closest('button') || target.closest('button')) return;
    if (!inCanvas(target)) return frameDown(win, event, target);
    // A mouse's own events are cancelled below: with this one cancelled the page would not get them.
    if (event.pointerType !== 'mouse') event.preventDefault();
    if (event.pointerType !== 'touch') {
      input.style.left = `${event.clientX - root.getBoundingClientRect().left}px`;
      input.style.top = `${event.clientY - root.getBoundingClientRect().top}px`;
      input.setAttribute('inputmode', 'text');
    }
    if (focused() !== input) focusInput();
    try {
      win.node.setPointerCapture(event.pointerId);
    } catch {
      // A pointer that is already gone.
    }
    if (event.pointerType === 'touch') return touchDown(win, event);
    if (event.button === 1) middleAt = event.timeStamp;
    if (event.button >= BUTTONS.length) return;
    hover(win, null, event);
    mouseDown(win, BUTTONS[event.button], event);
  }, { signal });

  root.addEventListener('pointermove', (event) => {
    if (drag) return dragged(event);
    if (event.pointerType === 'touch') return touchMove(event);
    // A second button pressed or released while one is down arrives as a move.
    if (event.button >= 0 && event.button < BUTTONS.length && pressed) {
      if (event.buttons & BIT_OF[event.button]) mouseDown(pressed.win, BUTTONS[event.button], event);
      else mouseUp(BUTTONS[event.button], event);
      return;
    }
    if (pressed) {
      // What was a drag is no click any more: its release has a count of 0, as on a desktop.
      if (!nearClick(event)) click = { count: 0 };
      const at = place(pressed.win, event);
      const inside = at[0] >= 0 && at[1] >= 0 && at[0] < pressed.win.width && at[1] < pressed.win.height;
      hover(inside ? pressed.win : null, null, event);
      return mouse(pressed.win, DRAGGED, pressed.button, at, mouseModifiers(event));
    }
    const { win, target } = windowUnder(event);
    const over = win && inCanvas(target) ? win : null;
    hover(over, null, event);
    if (over) mouse(over, MOVED, 0, place(over, event), mouseModifiers(event));
  }, { signal });

  root.addEventListener('pointerup', (event) => {
    if (event.button === 1) middleAt = event.timeStamp;
    if (drag?.pointer === event.pointerId) return endDrag();
    if (event.pointerType === 'touch') return touchEnd(event, false);
    if (event.button >= 0 && event.button < BUTTONS.length) mouseUp(BUTTONS[event.button], event);
  }, { signal });

  root.addEventListener('pointercancel', (event) => {
    if (drag?.pointer === event.pointerId) return endDrag();
    if (event.pointerType === 'touch') return touchEnd(event, true);
    releaseButtons(event);
  }, { signal });

  root.addEventListener('wheel', (event) => {
    const { win, target } = windowUnder(event);
    if (!win || !inCanvas(target) || event.ctrlKey) return; // Control is the browser's zoom
    event.preventDefault();
    let { deltaX, deltaY } = event;
    if (event.shiftKey && !deltaX) [deltaX, deltaY] = [deltaY, 0];
    wheel(win, place(win, event), event, deltaX, deltaY, event.deltaMode);
  }, { signal, passive: false });

  root.addEventListener('contextmenu', (event) => {
    if (windowOf(event.target)) event.preventDefault();
  }, { signal });
  // The buttons back and forward are the program's over its windows: there they do not leave the page.
  for (const name of ['mousedown', 'mouseup', 'auxclick']) {
    root.addEventListener(name, (event) => {
      const mine = windowOf(event.target) || pressed;
      if (mine && (event.button > 2 || name === 'mousedown') && !event.target.closest?.('button')) event.preventDefault();
    }, { signal });
  }
  // Pictures are dragged by Java, not by the browser.
  root.addEventListener('dragstart', (event) => event.preventDefault(), { signal });
  keyboardButton.addEventListener('click', () => showKeyboard(input.getAttribute('inputmode') !== 'text' || focused() !== input), { signal });

  // ---- keys ----

  const down = new Map(); // by the key's place: what its release says, and in which window it went down
  let composing = false;
  let paste = null; // the key press waiting for the text it pastes
  let escapedAt = -1e9;

  function key(win, id, code, char, modifiers, location) {
    send([KIND.KEY, win.id, id, code, char, modifiers, location, locks]);
  }

  /** `all`: also those that no window has got yet, whose release will not be seen here. */
  function releaseKeys(all = false) {
    for (const [id, held] of down) {
      // One that is held back goes down in the next window, and is released there.
      if (!held.win) {
        if (!all) continue;
        toKeyWindow((win) => key(win, KEY_RELEASED, held.code, held.char, 0, held.location));
      } else if (held.win === keyWindow) key(keyWindow, KEY_RELEASED, held.code, held.char, 0, held.location);
      down.delete(id);
    }
  }

  function press(entry) {
    const { code, char, modifiers, location, text, held } = entry;
    toKeyWindow((win) => {
      held.win = win;
      key(win, KEY_PRESSED, code, char, modifiers, location);
      if (text) send([KIND.TYPED, win.id], text);
      // A release that came before the pasted text did.
      if (entry.released) key(win, KEY_RELEASED, code, char, modifiers, location);
    });
  }

  function flushPaste(text) {
    const entry = paste;
    paste = null;
    if (entry) clearTimeout(entry.timer);
    if (text !== null) toKeyWindow(() => send([KIND.PASTE, 0], text));
    if (entry) press(entry);
  }

  input.addEventListener('keydown', (event) => {
    writeClipboard();
    if (composing || event.isComposing || event.keyCode === 229 || event.key === 'Dead' || event.key === 'Unidentified' || event.key === 'Process') return;
    if (!keyWindow && !heldKeys) return;
    if (event.key === 'Escape') escapedAt = event.timeStamp;
    // Escape, then Tab, leaves the windows: without it the keyboard could not get out.
    if (event.key === 'Tab' && event.timeStamp - escapedAt < 1000) return;
    const modifiers = keyModifiers(event, commandIsControl);
    const code = keyCode(event);
    const char = keyChar(event, code, modifiers);
    const location = keyLocation(event);
    const held = { code, char, location, win: null };
    const entry = { held, code, char, modifiers, location, text: typedText(event, char, modifiers) };
    down.set(event.code || event.key, held);
    const pasting = (code === 86 && modifiers & (MOD.CTRL | MOD.META)) || (code === VK.INSERT && modifiers & MOD.SHIFT);
    if (pasting) {
      // Java must have the text before the key that asks for it: the browser's paste event comes after keydown.
      flushPaste(null);
      paste = entry;
      entry.timer = setTimeout(() => flushPaste(null), 100);
      return;
    }
    const browsers = event.key === 'F5' || event.key === 'F11' || event.key === 'F12'
      || (modifiers & (MOD.CTRL | MOD.META) && modifiers & MOD.SHIFT && /^[ijr]$/i.test(event.key));
    if (!browsers) event.preventDefault();
    press(entry);
  }, { signal });

  input.addEventListener('keyup', (event) => {
    const id = event.code || event.key;
    const held = down.get(id);
    if (!held) return;
    down.delete(id);
    if (paste && paste.code === held.code) return void (paste.released = true);
    if (!keyWindow && !heldKeys) return;
    event.preventDefault();
    const modifiers = keyModifiers(event, commandIsControl);
    toKeyWindow((win) => key(win, KEY_RELEASED, held.code, held.char, modifiers, held.location));
  }, { signal });

  input.addEventListener('paste', (event) => {
    event.preventDefault();
    // A middle click pastes the last selection by itself on Linux; that click is Java's.
    if (event.timeStamp - middleAt < 500) return;
    flushPaste(event.clipboardData?.getData('text/plain') ?? '');
  }, { signal });

  function typed(text) {
    if (text) toKeyWindow((win) => send([KIND.TYPED, win.id], text.replace(/\r\n?/g, '\n')));
  }

  function tap(code, char) {
    toKeyWindow((win) => key(win, KEY_PRESSED, code, char, 0, LOCATION.STANDARD));
    typed(String.fromCharCode(char));
    toKeyWindow((win) => key(win, KEY_RELEASED, code, char, 0, LOCATION.STANDARD));
  }

  input.addEventListener('compositionstart', () => (composing = true), { signal });
  input.addEventListener('compositionend', (event) => {
    composing = false;
    typed(event.data);
    input.value = '';
  }, { signal });
  // Keyboards on screens press no keys that say which; what they delete and break says it here.
  input.addEventListener('beforeinput', (event) => {
    if (composing || event.isComposing) return;
    if (event.inputType === 'deleteContentBackward') tap(VK.BACK_SPACE, 8);
    else if (event.inputType === 'deleteContentForward') tap(VK.DELETE, 127);
    else if (event.inputType === 'insertLineBreak' || event.inputType === 'insertParagraph') tap(VK.ENTER, 10);
    else return;
    event.preventDefault();
  }, { signal });
  input.addEventListener('input', (event) => {
    if (composing || event.isComposing || event.inputType === 'insertCompositionText') return;
    if (event.inputType === 'insertText' || event.inputType === 'insertReplacementText') typed(event.data ?? input.value);
    input.value = '';
  }, { signal });
  input.addEventListener('blur', () => {
    flushPaste(null);
    releaseKeys(true);
  }, { signal });
  window.addEventListener('blur', () => {
    releaseKeys(true);
    copied = null;
  }, { signal });
  // What the person copies after it, here or in another window, is not to be written over by the program's older text.
  for (const name of ['copy', 'cut']) document.addEventListener(name, () => (copied = null), { signal });

  // ---- the screen ----

  let resizeFrame = 0;

  /** A picture enlarged by a whole number is sharpest in squares. */
  function sharpness(win) {
    const ratio = devicePixelRatio / win.ratio;
    win.node.classList.toggle('orv-pixelated', ratio >= 2 && Number.isInteger(ratio));
  }

  function screenChanged() {
    resizeFrame = 0;
    for (const win of windows.values()) sharpness(win);
    const next = measure();
    const sameSize = next.width === screen.width && next.height === screen.height;
    if (sameSize && next.scale === screen.scale) return;
    screen = next;
    flushMove();
    write(screenMessage(next.width, next.height, next.scale));
    if (sameSize) return;
    fillTries = 0;
    fill();
    for (const win of windows.values()) {
      // JavaFX resizes its own maximised windows; AWT leaves that to whoever moves windows.
      if (win !== primary && !group(win.id) && (win.state & MAXIMIZED) === MAXIMIZED) reshape(win, 0, 0, next.width, next.height);
    }
  }

  const screenMayHaveChanged = () => (resizeFrame ||= requestAnimationFrame(screenChanged));
  const observer = new ResizeObserver(screenMayHaveChanged);

  // The window dragged to a denser screen: a query matches one density, so it is asked anew each time. Zooming resizes too.
  window.addEventListener('resize', screenMayHaveChanged, { signal });
  let density = null;
  function watchDensity() {
    density?.removeEventListener('change', watchDensity);
    if (density) screenMayHaveChanged();
    density = matchMedia(`(resolution: ${devicePixelRatio}dppx)`);
    density.addEventListener('change', watchDensity);
  }

  // ---- the stream ----

  function detach() {
    controller.abort();
    observer.disconnect();
    density?.removeEventListener('change', watchDensity);
    cancelAnimationFrame(resizeFrame);
    cancelAnimationFrame(presentFrame);
    cancelAnimationFrame(drag?.frame);
    for (const touch of touches.values()) clearTimeout(touch.timer);
    clearTimeout(paste?.timer);
    clearTimeout(heldTimer);
    audio?.close().catch(() => {});
    stream.removeListener('data', onData);
    stream.removeListener('end', onEnd);
    stream.removeListener('drain', onDrain);
  }

  function fail(error) {
    if (closed) return;
    closed = true;
    detach();
    problem.textContent = `The program's windows stopped: ${error.message}`;
    problem.hidden = false;
    stream.destroy?.();
    if (listeners.has('error')) emit('error', error);
    else console.error('orivon windows:', error);
  }

  function onData(chunk) {
    if (closed) return;
    try {
      reader.push(chunk);
    } catch (error) {
      fail(error);
    }
  }

  /** Java has closed its end: its windows are gone. */
  function onEnd() {
    if (closed) return;
    try {
      reader.end();
    } catch (error) {
      return fail(error);
    }
    close(false);
    emit('close');
  }

  function onDrain() {
    congested = false;
    flushMove();
  }

  function onError(error) {
    writable = false;
    fail(error);
  }

  function close(endStream = true) {
    if (closed) return;
    closed = true;
    detach();
    root.remove();
    styleRoot.adoptedStyleSheets = styleRoot.adoptedStyleSheets.filter((each) => each !== sheet);
    windows.clear();
    order = [];
    if (endStream) stream.end?.();
  }

  const describe = (win) => ({
    id: win.id, kind: win.kind, owner: win.owner, title: win.title, x: win.x, y: win.y, width: win.width, height: win.height,
    visible: win.visible, state: win.state, resizable: win.resizable, onTop: win.onTop, active: win.active, blocked: win.blocked,
  });

  screen = measure();
  watchDensity();
  write(screenMessage(screen.width, screen.height, screen.scale));
  stream.on('data', onData);
  stream.on('end', onEnd);
  stream.on('close', onEnd);
  stream.on('drain', onDrain);
  stream.on('error', onError); // never removed: a stream's late error must not be uncaught
  observer.observe(root);

  return {
    close: () => close(true),
    /** Bottom to top. */
    windows: () => order.map((id) => describe(windows.get(id))),
    on(name, fn) {
      if (!listeners.has(name)) listeners.set(name, new Set());
      listeners.get(name).add(fn);
      return () => listeners.get(name).delete(fn);
    },
  };
}
