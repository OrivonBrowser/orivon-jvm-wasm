// SPDX-License-Identifier: MIT
// windows.js in a real Chromium, against the stand-in for Java: what is drawn pixel by pixel, and what real input
// becomes on the wire.
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { after, before, beforeEach, describe, test } from 'node:test';
import { open } from './browser.mjs';

const stream = [...readFileSync(new URL('fixtures/recorded.bin', import.meta.url))];
const picture = readFileSync(new URL('fixtures/recorded.picture', import.meta.url)).toString().trim();

// The harness is at 20,30 of the viewport, 640x480.
const ORIGIN = { x: 20, y: 30 };
let browser, page, cdp;

const start = (options) => page.evaluate((o) => T.start(o), options);
const command = (name, ...args) => page.evaluate(([n, a]) => T.java.command(T.OPS[n], ...a), [name, args]);
const frame = () => page.evaluate(() => new Promise((r) => requestAnimationFrame(() => requestAnimationFrame(r))));
/** What the page sent since the last call, moves and presented left out unless asked. */
const sent = (all = false) => page.evaluate((everything) => T.java.received.splice(0).filter((m) => everything || (m.type === 'event' && !(m.data[0] === 1 && (m.data[2] === 503 || m.data[2] === 504 || m.data[2] === 505)))), all);
const events = async () => (await sent()).map((m) => (m.text === null ? m.data.slice(0, 9) : [...m.data.slice(0, 2), m.text]));

/** A frame (kind 1) at 100,50 of the screen, 300x200, painted grey, active. */
async function frameWindow(id = 1, { x = 100, y = 50, width = 300, height = 200, kind = 1, owner = 0, title = 'One', resizable = 1, show = 1, active = 1 } = {}) {
  await command('CREATE', id, kind, owner);
  await command('TITLE', id, 0, 0, 0, 0, title);
  await command('RESIZABLE', id, resizable);
  await command('BOUNDS', id, x, y, width, height);
  if (show) await command('SHOW', id, 1);
  await page.evaluate(([i, w, h]) => T.java.pixels(i, w, h, 0, 0, w, h, new Uint8Array(w * h * 4).fill(200).map((v, k) => (k % 4 === 3 ? 255 : v))), [id, width, height]);
  if (active) await command('ACTIVE', id, 1);
  await frame();
}
/** A place in window 1 as the viewport's. */
const at = (x, y, wx = 100, wy = 50) => [ORIGIN.x + wx + x, ORIGIN.y + wy + y];

before(async () => {
  browser = await open();
  ({ page, cdp } = browser);
});
after(() => browser.close());
beforeEach(async () => {
  browser.faults.length = 0;
  await browser.goto();
  await page.waitForFunction(() => window.T);
});

describe('drawing', () => {
  const canvasHex = () => page.evaluate(() => {
    const c = document.querySelector('.orv-canvas');
    const d = c.getContext('2d').getImageData(0, 0, c.width, c.height).data;
    let hex = '';
    for (let i = 0; i < d.length; i += 4) hex += (d[i + 3] === 255 ? ((d[i] << 16) | (d[i + 1] << 8) | d[i + 2]).toString(16).padStart(6, '0') : 'xxxxxx');
    return hex;
  });

  for (const piece of [0, 1, 7, 37, 4096]) {
    test(`what wasm_display.c recorded, in pieces of ${piece || 'any size'}, pixel by pixel`, async () => {
      await start();
      await page.evaluate(([bytes, n]) => { T.java.chunk = n; T.java.send(new Uint8Array(bytes)); }, [stream, piece]);
      await frame();
      assert.equal(await canvasHex(), picture);
      assert.deepEqual(await page.evaluate(() => T.events.map((e) => e[0])), ['window', 'title', 'clipboard', 'beep']);
      assert.equal(await page.locator('.orv-window').getAttribute('aria-label'), 'Recorded \u00e9 \ud834\udd1e');
      assert.equal(await page.locator('.orv-windows').getAttribute('data-cursor'), 'text');
      assert.ok(Math.abs((await page.evaluate(() => Number(document.querySelector('.orv-window').style.opacity))) - 200 / 255) < 0.001);
      assert.deepEqual(browser.faults, []);
    });
  }

  test('the picture is what the screen shows, at the window\'s place', async () => {
    await start();
    await page.evaluate((bytes) => T.java.send(new Uint8Array(bytes)), stream);
    await command('OPACITY', 1, 255);
    await frame();
    const shot = await page.screenshot({ clip: { x: ORIGIN.x + 10, y: ORIGIN.y + 20, width: 64, height: 48 } });
    const hex = await page.evaluate(async (b64) => {
      const image = await createImageBitmap(new Blob([Uint8Array.from(atob(b64), (c) => c.charCodeAt(0))], { type: 'image/png' }));
      const c = new OffscreenCanvas(64, 48).getContext('2d');
      c.drawImage(image, 0, 0);
      const d = c.getImageData(0, 0, 64, 48).data;
      let out = '';
      for (let i = 0; i < d.length; i += 4) out += ((d[i] << 16) | (d[i + 1] << 8) | d[i + 2]).toString(16).padStart(6, '0');
      return out;
    }, shot.toString('base64'));
    assert.equal(hex, picture);
  });

  test('PRESENTED answers a picture at once, and the next one of the same frame in the next frame', async () => {
    await start();
    await frameWindow();
    await sent(true);
    const count = () => page.evaluate(() => T.java.received.filter((m) => m.type === 'presented').length);
    const now = await page.evaluate(() => new Promise((resolve) => {
      const counts = [], picture = () => T.java.pixels(1, 300, 200, 0, 0, 1, 1, new Uint8Array(4));
      const note = () => counts.push(T.java.received.filter((m) => m.type === 'presented').length);
      // From the start of a frame, which nothing was answered in.
      requestAnimationFrame(() => {
        picture();
        note();
        picture();
        note();
        requestAnimationFrame(() => requestAnimationFrame(() => { note(); resolve(counts); }));
      });
    }));
    assert.deepEqual(now, [1, 1, 2]);
    await frame();
    assert.equal(await count(), 2);
  });

  test('pixels of a window that is gone are taken and answered', async () => {
    await start();
    await frameWindow();
    await command('DISPOSE', 1);
    await sent(true);
    await page.evaluate(() => T.java.pixels(1, 4, 4, 0, 0, 4, 4, new Uint8Array(64)));
    await frame();
    assert.deepEqual(await sent(true), [{ type: 'presented', window: 1 }]);
    assert.deepEqual(browser.faults, []);
  });
});

describe('the screen and the frame', () => {
  test('the screen is the element, first and after a change', async () => {
    await start();
    assert.deepEqual(await sent(true), [{ type: 'screen', width: 640, height: 480, scale: 100 }]);
    await page.evaluate(() => Object.assign(document.getElementById('screen').style, { width: '500px', height: '400px' }));
    await frame();
    assert.deepEqual(await sent(true), [{ type: 'screen', width: 500, height: 400, scale: 100 }]);
  });

  test('a frame has a title and buttons with names, a plain window has neither', async () => {
    await start();
    await frameWindow();
    await frameWindow(2, { kind: 0, title: 'Two', x: 0, y: 0 });
    const one = page.locator('[data-window="1"]');
    assert.equal(await one.locator('.orv-name').textContent(), 'One');
    assert.equal(await one.getAttribute('role'), 'group');
    assert.equal(await page.getByRole('button', { name: 'Close' }).count(), 1);
    assert.equal(await page.locator('[data-window="2"] .orv-frame').count(), 0);
  });

  test('the buttons of the title ask Java; minimised windows wait at the bottom', async () => {
    await start();
    await frameWindow();
    await sent();
    await page.getByRole('button', { name: 'Close' }).click();
    assert.deepEqual(await events(), [[10, 1, 0, 0, 0, 0, 0, 0, 0], [5, 1, 0, 0, 0, 0, 0, 0, 0]]);
    await page.getByRole('button', { name: 'Maximise' }).click();
    assert.deepEqual((await events())[1], [7, 1, 6, 0, 0, 0, 0, 0, 0]);
    await page.getByRole('button', { name: 'Minimise' }).click();
    assert.deepEqual((await events())[1], [7, 1, 1, 0, 0, 0, 0, 0, 0]);
    await command('STATE', 1, 1);
    assert.equal(await page.locator('[data-window="1"]').isHidden(), true);
    await page.getByRole('button', { name: 'Restore One' }).click();
    assert.deepEqual(await events(), [[7, 1, 0, 0, 0, 0, 0, 0, 0]]);
  });

  async function drag(from, to) {
    await page.mouse.move(...from);
    await page.mouse.down();
    await page.mouse.move(...to, { steps: 4 });
    await page.mouse.up();
    await frame();
  }

  test('dragging the title moves the window and dragging an edge resizes it', async () => {
    await start();
    await frameWindow();
    await command('LIMITS', 1, 200, 150, 350, 1000);
    await sent();
    await drag(at(100, 14), at(130, 34));
    let got = await events();
    assert.deepEqual(got[0], [10, 1, 0, 0, 0, 0, 0, 0, 0]);
    assert.deepEqual(got.at(-1), [6, 1, 130, 70, 300, 200, 0, 0, 0]);
    // The bottom right corner, past the largest width.
    await drag(at(298, 198, 130, 70), at(498, 248, 130, 70));
    assert.deepEqual((await events()).at(-1), [6, 1, 130, 70, 350, 250, 0, 0, 0]);
    // The left edge, past the smallest.
    await drag(at(1, 100, 130, 70), at(301, 100, 130, 70));
    assert.deepEqual((await events()).at(-1), [6, 1, 280, 70, 200, 250, 0, 0, 0]);
    assert.equal(await page.evaluate(() => document.querySelector('[data-window="1"]').style.left), '280px');
  });

  test('a window that may not be resized has no edges and no maximise', async () => {
    await start();
    await frameWindow(1, { resizable: 0 });
    assert.equal(await page.locator('.orv-edge').first().isHidden(), true);
    assert.equal(await page.getByRole('button', { name: 'Maximise' }).count(), 0);
  });

  test('order: front, back, on top, and what a window owns stays above it', async () => {
    await start();
    await frameWindow(1, { x: 0, y: 0 });
    await frameWindow(2, { x: 10, y: 10, title: 'Two' });
    await frameWindow(3, { x: 20, y: 20, kind: 2, owner: 1, title: 'Dialog' });
    const top = () => page.evaluate(([x, y]) => document.elementFromPoint(x, y)?.closest('.orv-window').dataset.window, [ORIGIN.x + 100, ORIGIN.y + 100]);
    assert.equal(await top(), '3');
    await command('FRONT', 2);
    assert.equal(await top(), '2');
    await command('FRONT', 1);
    assert.equal(await top(), '3');
    await command('BACK', 1);
    assert.equal(await top(), '2');
    await command('ON_TOP', 1, 1);
    assert.equal(await top(), '3');
    await command('SHOW', 3, 0);
    assert.equal(await top(), '1');
  });

  test('a blocked window says so', async () => {
    await start();
    await frameWindow();
    await command('BLOCKED', 1, 1);
    assert.equal(await page.locator('[data-window="1"].orv-blocked').count(), 1);
    await command('BLOCKED', 1, 0);
    assert.equal(await page.locator('[data-window="1"].orv-blocked').count(), 0);
  });

  test('single: the main window fills the element with no frame and follows its size; a dialog keeps its own', async () => {
    await start({ single: true });
    await sent(true);
    await frameWindow();
    const reshaped = (await sent()).filter((m) => m.data[0] === 6).map((m) => m.data.slice(0, 6));
    assert.deepEqual(reshaped, [[6, 1, -4, -28, 648, 512]]);
    const box = await page.locator('[data-window="1"]').boundingBox();
    assert.deepEqual([box.x, box.y, box.width, box.height], [ORIGIN.x - 4, ORIGIN.y - 28, 648, 512]);
    assert.equal(await page.locator('.orv-title').isHidden(), true);
    await frameWindow(2, { kind: 2, owner: 1, title: 'Dialog' });
    assert.equal(await page.locator('[data-window="2"] .orv-title').isVisible(), true);
    await sent();
    await page.evaluate(() => (document.getElementById('screen').style.width = '500px'));
    await frame();
    assert.deepEqual((await sent()).map((m) => m.data.slice(0, 6)), [[6, 1, -4, -28, 508, 512]]);
    // A program that insists on its own size gets it in the end.
    for (let i = 0; i < 10; i++) await command('BOUNDS', 1, 0, 0, 200, 100);
    assert.ok((await sent()).length <= 3);
    await command('DISPOSE', 1);
  });

  test('light and dark', async () => {
    await start();
    await frameWindow();
    const colour = () => page.evaluate(() => getComputedStyle(document.querySelector('.orv-frame')).borderTopColor);
    await page.emulateMedia({ colorScheme: 'light' });
    assert.equal(await colour(), 'rgb(228, 228, 231)');
    await page.emulateMedia({ colorScheme: 'dark' });
    assert.equal(await colour(), 'rgb(39, 39, 42)');
    await page.emulateMedia({ colorScheme: null });
    assert.deepEqual(await page.evaluate(() => T.violations), []);
  });
});

describe('the mouse', () => {
  const mouse = (id, button, x, y, modifiers, clicks, popup = 0) => [1, 1, id, button, x, y, modifiers, clicks, popup];

  test('move, enter, leave, press, release, drag outside', async () => {
    await start();
    await frameWindow();
    await sent();
    await page.mouse.move(...at(50, 60));
    await page.mouse.down();
    await page.mouse.move(...at(400, 60));
    await page.mouse.up();
    const got = (await sent(true)).filter((m) => m.type === 'event').map((m) => m.data.slice(0, 9));
    assert.deepEqual(got, [
      mouse(504, 0, 50, 60, 0, 0), mouse(503, 0, 50, 60, 0, 0), mouse(501, 1, 50, 60, 1024, 1),
      mouse(505, 0, 400, 60, 1024, 0), mouse(506, 1, 400, 60, 1024, 0),
      // The release of a drag is the end of no click: desktop Java on X11 counts 0 (tests/gui/mouse.mjs).
      mouse(502, 1, 400, 60, 0, 0),
    ]);
  });

  test('click counts, modifiers, the other buttons and the menu\'s', async () => {
    await start();
    await frameWindow();
    await sent();
    await page.mouse.click(...at(50, 60), { clickCount: 2 });
    let got = await events();
    assert.deepEqual(got.map((m) => [m[2], m[7]]), [[501, 1], [502, 1], [501, 2], [502, 2]]);
    await page.keyboard.down('Shift');
    await page.mouse.click(...at(90, 90), { button: 'right' });
    await page.keyboard.up('Shift');
    got = (await events()).filter((m) => m[0] === 1);
    assert.deepEqual(got, [mouse(501, 3, 90, 90, 4096 | 64, 1, 1), mouse(502, 3, 90, 90, 64, 1)]);
    await page.mouse.click(...at(70, 70), { button: 'middle' });
    assert.deepEqual((await events()).map((m) => [m[2], m[3], m[6]]), [[501, 2, 2048], [502, 2, 0]]);
    // A second button while the first is held.
    await page.mouse.move(...at(60, 60));
    await page.mouse.down();
    await page.mouse.down({ button: 'right' });
    await page.mouse.up({ button: 'right' });
    await page.mouse.up();
    assert.deepEqual((await events()).map((m) => [m[2], m[3]]), [[501, 1], [501, 3], [502, 3], [502, 1]]);
  });

  test('back and forward are the program\'s fourth and fifth button, and do not leave the page', async () => {
    const press = async (x, y, button, bit) => {
      await cdp.send('Input.dispatchMouseEvent', { type: 'mousePressed', x, y, button, buttons: bit, clickCount: 1 });
      await cdp.send('Input.dispatchMouseEvent', { type: 'mouseReleased', x, y, button, buttons: 0, clickCount: 1 });
    };
    const address = page.url();
    await page.goto('about:blank');
    await browser.goto();
    await page.waitForFunction(() => window.T);
    await start();
    await frameWindow();
    await sent();
    const [x, y] = at(50, 60);
    await press(x, y, 'back', 8);
    await press(x, y, 'forward', 16);
    assert.deepEqual((await events()).map((e) => e.slice(2, 7)), [[501, 4, 50, 60, 16384], [502, 4, 50, 60, 0], [501, 5, 50, 60, 32768], [502, 5, 50, 60, 0]]);
    await new Promise((r) => setTimeout(r, 500));
    assert.equal(page.url(), address);
  });

  test('over what a popup of JavaFX\'s leaves clear, the mouse is the window\'s below', async () => {
    await start();
    await frameWindow();
    // 60x40 at 40,50 of the window: a shadow of 10 round what is solid.
    await command('CREATE', 2, 3, 1);
    await command('BOUNDS', 2, 140, 100, 60, 40);
    await command('SHOW', 2, 1);
    await page.evaluate(() => T.java.pixels(2, 60, 40, 0, 0, 60, 40, new Uint8Array(60 * 40 * 4).map((v, k) => {
      const x = (k >> 2) % 60, y = Math.floor((k >> 2) / 60);
      return k % 4 !== 3 ? 90 : x < 10 || y < 10 || x >= 50 || y >= 30 ? 60 : 255;
    })));
    await frame();
    const moves = async () => (await sent(true)).filter((m) => m.type === 'event' && m.data[0] === 1).map((m) => m.data.slice(1, 3).join());
    await page.mouse.move(...at(20, 60));
    await moves();
    await page.mouse.move(...at(44, 60));
    assert.deepEqual(await moves(), ['1,503']);
    await page.mouse.down();
    await page.mouse.up();
    assert.deepEqual(await moves(), ['1,501', '1,502']);
    await page.mouse.move(...at(60, 70));
    assert.deepEqual(await moves(), ['1,505', '2,504', '2,503']);
  });

  test('the frame\'s press is FRAME, not a mouse event', async () => {
    await start();
    await frameWindow();
    await sent();
    await page.mouse.click(...at(100, 14));
    assert.deepEqual(await events(), [[10, 1, 0, 0, 0, 0, 0, 0, 0]]);
  });

  test('the wheel: whole notches for AWT, fractions for JavaFX, Shift for sideways', async () => {
    await start();
    await frameWindow();
    await frameWindow((1 << 20) + 1, { x: 400, y: 50, width: 200, title: 'FX' });
    await page.mouse.move(...at(50, 60));
    await sent();
    await page.mouse.wheel(0, 100);
    await page.mouse.wheel(0, -200);
    await page.mouse.wheel(120, 0);
    for (let i = 0; i < 5; i++) await page.mouse.wheel(0, 30);
    await frame();
    assert.deepEqual(await events(), [
      [2, 1, 50, 60, 0, 100, 0, 0, 0], [2, 1, 50, 60, 0, -200, 0, 0, 0], [2, 1, 50, 60, 64, 100, 0, 0, 0], [2, 1, 50, 60, 0, 100, 0, 0, 0],
    ]);
    await page.mouse.move(...at(50, 60, 400, 50));
    await sent();
    await page.mouse.wheel(0, 30);
    await frame();
    assert.deepEqual(await events(), [[2, (1 << 20) + 1, 50, 60, 0, 30, 0, 0, 0]]);
  });
});

describe('the keyboard', () => {
  const key = (id, code, char, modifiers = 0, location = 1) => [3, 1, id, code, char, modifiers, location, 8, 0]; // 8: the keys that lock are known, and none is on
  async function ready() {
    await start();
    await frameWindow();
    await sent();
  }
  /** A key as the browser gets one from a keyboard of any layout. */
  async function press(k, code, extra = {}) {
    const base = { key: k, code, modifiers: 0, ...extra };
    await cdp.send('Input.dispatchKeyEvent', { type: k.length === 1 && !(base.modifiers & 6) ? 'keyDown' : 'rawKeyDown', text: k.length === 1 && !(base.modifiers & 6) ? k : undefined, ...base });
    await cdp.send('Input.dispatchKeyEvent', { type: 'keyUp', ...base });
  }

  test('a letter, a capital, Enter, Backspace, an arrow, with Java\'s codes, characters and places', async () => {
    await ready();
    await page.keyboard.press('a');
    assert.deepEqual(await events(), [key(401, 65, 97), [4, 1, 'a'], key(402, 65, 97)]);
    await page.keyboard.press('Shift+KeyA');
    assert.deepEqual(await events(), [key(401, 16, 65535, 64, 2), key(401, 65, 65, 64), [4, 1, 'A'], key(402, 65, 65, 64), key(402, 16, 65535, 0, 2)]);
    await page.keyboard.press('Enter');
    assert.deepEqual(await events(), [key(401, 10, 10), [4, 1, '\n'], key(402, 10, 10)]);
    await page.keyboard.press('Backspace');
    assert.deepEqual(await events(), [key(401, 8, 8), [4, 1, '\b'], key(402, 8, 8)]);
    await page.keyboard.press('ArrowUp');
    assert.deepEqual(await events(), [key(401, 38, 65535), key(402, 38, 65535)]);
    await page.keyboard.press('ControlRight');
    assert.deepEqual(await events(), [key(401, 17, 65535, 128, 3), key(402, 17, 65535, 0, 3)]);
    // With NumLock, which the headless keyboard has not.
    await press('7', 'Numpad7', { location: 3, isKeypad: true });
    assert.deepEqual((await events())[0].slice(3, 7), [103, 55, 0, 4]);
    await page.keyboard.press('Control+KeyA');
    assert.deepEqual((await events())[1], key(401, 65, 1, 128));
  });

  test('other layouts: the character is the browser\'s, the code the key\'s', async () => {
    await ready();
    await press('\u00e9', 'Digit2');
    await press('a', 'KeyQ');
    await press('\u0444', 'KeyA');
    const got = await events();
    assert.deepEqual(got.filter((m) => m[2] === 401).map((m) => [m[3], m[4]]), [[50, 0xe9], [65, 97], [65, 0x444]]);
    assert.deepEqual(got.filter((m) => m[0] === 4).map((m) => m[2]), ['\u00e9', 'a', '\u0444']);
  });

  test('an input method\'s text is typed whole, and no key events with it', async () => {
    await ready();
    await cdp.send('Input.imeSetComposition', { text: '\u306b', selectionStart: 1, selectionEnd: 1 });
    await cdp.send('Input.imeSetComposition', { text: '\u65e5\u672c', selectionStart: 2, selectionEnd: 2 });
    await cdp.send('Input.insertText', { text: '\u65e5\u672c' });
    assert.deepEqual(await events(), [[4, 1, '\u65e5\u672c']]);
    // And text with no key, as a phone's keyboard or a picker sends it.
    await cdp.send('Input.insertText', { text: 'word \ud83d\ude00' });
    assert.deepEqual(await events(), [[4, 1, 'word \ud83d\ude00']]);
  });

  test('keys held when the focus goes are released', async () => {
    await ready();
    await page.keyboard.down('a');
    await page.evaluate(() => document.activeElement.blur());
    assert.deepEqual((await events()).map((m) => m[2] === 402), [false, false, true]);
    await page.keyboard.up('a');
  });

  test('paste: Java has the text before the key', async () => {
    await ready();
    await page.evaluate(() => navigator.clipboard.writeText('from the page\nline'));
    await page.keyboard.press('Control+KeyV');
    await frame();
    const got = await events();
    assert.deepEqual(got.filter((m) => m[0] === 9 || m[3] === 86).map((m) => [m[0], m[2]]), [[9, 'from the page\nline'], [3, 401], [3, 402]]);
  });

  test('copy: what Java copied is on the page\'s clipboard', async () => {
    await ready();
    await command('CLIPBOARD', 0, 0, 0, 0, 0, 'from Java');
    await frame();
    assert.equal(await page.evaluate(() => navigator.clipboard.readText()), 'from Java');
  });

  test('copy: a text the browser would not take is not written over what the person copied since', async () => {
    await page.evaluate(() => { globalThis.taken = []; let refuse = true; globalThis.clip = { writeText: async (text) => { if (refuse) { refuse = false; throw new Error('no press yet'); } taken.push(text); } }; T.start({ clipboard: clip }); });
    await frameWindow();
    await command('CLIPBOARD', 0, 0, 0, 0, 0, 'old');
    await frame();
    await page.evaluate(() => window.dispatchEvent(new Event('blur')));
    await page.keyboard.press('KeyA');
    assert.deepEqual(await page.evaluate(() => taken), []);
    await command('CLIPBOARD', 0, 0, 0, 0, 0, 'new');
    await frame();
    assert.deepEqual(await page.evaluate(() => taken), ['new']);
  });

  test('Escape, then Tab, leaves the windows; Tab alone is Java\'s', async () => {
    await ready();
    await page.keyboard.press('Tab');
    assert.equal(await page.evaluate(() => document.activeElement.className), 'orv-input');
    await page.keyboard.press('Escape');
    await page.keyboard.press('Tab');
    assert.notEqual(await page.evaluate(() => document.activeElement.className), 'orv-input');
  });

  test('two toolkits: the one that loses the active window is told', async () => {
    await ready();
    await frameWindow((1 << 20) + 1, { x: 0, title: 'FX' });
    assert.deepEqual((await events()).filter((m) => m[0] === 11), [[11, 1, 0, 0, 0, 0, 0, 0, 0]]);
  });

  test('what is typed while Java changes the active window goes to the new one, and none is lost', async () => {
    await start();
    await frameWindow(1);
    await frameWindow(2, { x: 10, y: 260, title: 'Two' });
    await sent(true);
    await page.mouse.click(...at(50, 60));
    // Java has not said yet that window 1 is the active one now.
    await page.keyboard.down('Control');
    await page.keyboard.press('a');
    await command('ACTIVE', 2, 0);
    await page.keyboard.press('c');
    await command('ACTIVE', 1, 1);
    await page.keyboard.up('Control');
    const keys = (await events()).filter((e) => e[0] === 3).map((e) => e.slice(1, 4));
    assert.deepEqual(keys, [[1, 401, 17], [1, 401, 65], [1, 402, 65], [1, 401, 67], [1, 402, 67], [1, 402, 17]]);
  });

  test('a window that a press does not make active keeps the keys from the old one for a moment only', async () => {
    await start();
    await frameWindow(1);
    await frameWindow(2, { x: 10, y: 260, title: 'Two' });
    await sent(true);
    await page.mouse.click(...at(50, 60));
    await page.keyboard.press('x');
    assert.deepEqual((await events()).filter((e) => e[0] === 3), []);
    await page.waitForFunction(() => T.java.received.some((m) => m.type === 'event' && m.data[0] === 3));
    assert.deepEqual((await events()).filter((e) => e[0] === 3).map((e) => e.slice(1, 4)), [[2, 401, 88], [2, 402, 88]]);
  });
});

describe('a stream that ends', () => {
  test('one that breaks the rules says so, ends the stream, and nothing hangs', async () => {
    await start();
    await frameWindow();
    await page.evaluate(() => T.java.send(new Uint8Array([1, 0, 0, 0, 17, 0, 0, 0, 0])));
    assert.match((await page.evaluate(() => T.errors))[0], /COMMAND of 1 bytes/);
    assert.match(await page.getByRole('alert').textContent(), /windows stopped/);
    assert.equal(await page.evaluate(() => T.java.destroyed), true);
    await sent(true);
    await page.mouse.click(...at(50, 60));
    assert.deepEqual(await sent(true), []);
  });

  test('Java\'s end takes the windows away; one in the middle of a message is an error', async () => {
    await start();
    await frameWindow();
    await page.evaluate(() => T.java.emit('end'));
    assert.equal(await page.locator('.orv-windows').count(), 0);
    assert.deepEqual(await page.evaluate(() => T.events.at(-1)), ['close', null]);
    assert.equal(await page.evaluate(() => document.adoptedStyleSheets.length), 0);
    await start();
    await page.evaluate(() => { T.java.send(new Uint8Array([28, 0, 0])); T.java.emit('end'); });
    assert.match((await page.evaluate(() => T.errors))[0], /middle of a message/);
  });

  test('close() takes everything away and ends the stream', async () => {
    await start();
    await frameWindow();
    await page.evaluate(() => T.shown.close());
    assert.equal(await page.locator('.orv-windows').count(), 0);
    assert.equal(await page.evaluate(() => T.java.ended), true);
    await page.mouse.click(...at(50, 60));
    assert.deepEqual(browser.faults, []);
  });
});

test('the demo: drawn, typed into, and its dialog opened and closed', async () => {
  await browser.goto('demo/windows.html');
  const canvas = page.locator('.orv-canvas').first();
  await canvas.waitFor();
  await canvas.click({ position: { x: 90, y: 55 } });
  await page.getByRole('dialog', { name: 'A dialog' }).waitFor();
  assert.equal(await page.locator('.orv-window.orv-blocked').count(), 1);
  await page.getByRole('dialog').getByRole('button', { name: 'Close' }).click();
  assert.equal(await page.locator('.orv-window').count(), 1);
  assert.deepEqual(browser.faults, []);
});
