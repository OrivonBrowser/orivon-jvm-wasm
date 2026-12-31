// SPDX-License-Identifier: MIT
// Fingers: what a phone's screen sends is Java's mouse and wheel.
import assert from 'node:assert/strict';
import { after, before, beforeEach, test } from 'node:test';
import { open } from './browser.mjs';

let browser, page, cdp;
before(async () => {
  browser = await open({ hasTouch: true, isMobile: true });
  ({ page, cdp } = browser);
});
after(() => browser.close());
beforeEach(async () => {
  await browser.goto();
  await page.waitForFunction(() => window.T);
  await page.evaluate(() => {
    T.start();
    const c = (name, ...args) => T.java.command(T.OPS[name], ...args);
    c('CREATE', 1, 1, 0);
    c('BOUNDS', 1, 0, 0, 300, 300);
    c('SHOW', 1, 1);
    c('ACTIVE', 1, 1);
    T.java.pixels(1, 300, 300, 0, 0, 300, 300, new Uint8Array(360000).fill(255));
    T.java.received.length = 0;
  });
});

// The harness's screen is at 20,30.
const finger = (x, y, id = 0) => ({ x: 20 + x, y: 30 + y, id });
const touch = (type, ...points) => cdp.send('Input.dispatchTouchEvent', { type, touchPoints: points });
const mouse = async () => {
  await page.evaluate(() => new Promise((r) => requestAnimationFrame(() => requestAnimationFrame(r))));
  return page.evaluate(() => T.java.received.splice(0).filter((m) => m.type === 'event' && (m.data[0] === 1 || m.data[0] === 2)).map((m) => m.data.slice(0, 9)));
};

test('a tap is a press and a release, and two taps count two', async () => {
  for (let i = 0; i < 2; i++) {
    await touch('touchStart', finger(50, 60));
    await touch('touchEnd');
  }
  const got = (await mouse()).filter((m) => m[2] === 501 || m[2] === 502);
  assert.deepEqual(got.map((m) => [m[2], m[3], m[4], m[5], m[7]]), [[501, 1, 50, 60, 1], [502, 1, 50, 60, 1], [501, 1, 50, 60, 2], [502, 1, 50, 60, 2]]);
  assert.equal(await page.getByRole('button', { name: 'Keyboard' }).isVisible(), true);
});

test('a finger held still is the menu\'s press, and no click', async () => {
  await touch('touchStart', finger(50, 60));
  await new Promise((r) => setTimeout(r, 700));
  await touch('touchEnd');
  const got = (await mouse()).filter((m) => m[2] === 501 || m[2] === 502);
  assert.deepEqual(got.map((m) => [m[2], m[3], m[8]]), [[501, 3, 1], [502, 3, 0]]);
});

test('a finger that moves drags, from where it began', async () => {
  await touch('touchStart', finger(50, 60));
  await touch('touchMove', finger(80, 90));
  await touch('touchMove', finger(100, 90));
  await touch('touchEnd');
  const got = (await mouse()).filter((m) => m[2] === 501 || m[2] === 506 || m[2] === 502);
  // A press counts 1, and a drag and its release count 0, as with a mouse.
  assert.deepEqual(got.map((m) => [m[2], m[4], m[5], m[7]]), [[501, 50, 60, 1], [506, 80, 90, 0], [506, 100, 90, 0], [502, 100, 90, 0]]);
});

test('two fingers scroll, and click nothing', async () => {
  await touch('touchStart', finger(50, 200, 0));
  await touch('touchStart', finger(50, 200, 0), finger(100, 200, 1));
  for (let y = 180; y >= 0; y -= 20) await touch('touchMove', finger(50, y, 0), finger(100, y, 1));
  await touch('touchEnd');
  const got = await mouse();
  assert.equal(got.filter((m) => m[2] === 501).length, 0);
  const rotation = got.filter((m) => m[0] === 2).reduce((sum, m) => sum + m[5], 0);
  // 200 px up: the content goes up, which is Java's wheel towards the user.
  assert.ok(rotation >= 100 && rotation <= 200, String(rotation));
});

test('the keyboard button and a tap on text ask for the screen\'s keyboard', async () => {
  const mode = () => page.evaluate(() => document.querySelector('.orv-input').getAttribute('inputmode'));
  assert.equal(await mode(), 'none');
  await touch('touchStart', finger(50, 60));
  await touch('touchEnd');
  assert.equal(await mode(), 'none');
  await page.getByRole('button', { name: 'Keyboard' }).tap();
  assert.equal(await mode(), 'text');
  assert.equal(await page.evaluate(() => document.activeElement.className), 'orv-input');
  await page.evaluate(() => T.java.command(T.OPS.CURSOR, 0, 0));
  await touch('touchStart', finger(50, 60));
  await touch('touchEnd');
  assert.equal(await mode(), 'none');
  await page.evaluate(() => T.java.command(T.OPS.CURSOR, 0, 2));
  await touch('touchStart', finger(50, 60));
  await touch('touchEnd');
  assert.equal(await mode(), 'text');
});

test('once Java says which field has the focus, that decides', async () => {
  const mode = () => page.evaluate(() => document.querySelector('.orv-input').getAttribute('inputmode'));
  const say = (op, ...args) => page.evaluate(([name, a]) => T.java.command(T.OPS[name], ...a), [op, args]);
  const tap = async () => {
    await touch('touchStart', finger(50, 60));
    await touch('touchEnd');
  };
  // A dialog that opens by itself, before any finger: nothing pops up.
  await say('TEXT_INPUT', 1, 1);
  assert.equal(await mode(), 'none');
  await say('TEXT_INPUT', 1, 0);
  await tap();
  assert.equal(await mode(), 'none');
  await say('TEXT_INPUT', 1, 1);
  assert.equal(await mode(), 'text');
  await say('TEXT_INPUT', 1, 0);
  assert.equal(await mode(), 'none');
  // The user closed the keyboard and taps the field again, which has the focus still.
  await say('TEXT_INPUT', 1, 1);
  await page.getByRole('button', { name: 'Keyboard' }).tap();
  assert.equal(await mode(), 'none');
  await say('CURSOR', 0, 2);
  await tap();
  assert.equal(await mode(), 'text');
  // Elsewhere in the same window, with the field's focus unchanged: it stays.
  await say('CURSOR', 0, 0);
  await tap();
  assert.equal(await mode(), 'text');
  assert.deepEqual(browser.faults, []);
});
