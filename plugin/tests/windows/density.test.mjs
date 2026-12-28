// SPDX-License-Identifier: MIT
// Screens with more than one pixel to a CSS pixel: what SCREEN says, and where a picture of either scale is drawn.
import assert from 'node:assert/strict';
import { after, before, beforeEach, test } from 'node:test';
import { open } from './browser.mjs';

let browser, page, cdp;
const frame = () => page.evaluate(() => new Promise((r) => requestAnimationFrame(() => requestAnimationFrame(r))));
const command = (name, ...args) => page.evaluate(([n, a]) => T.java.command(T.OPS[n], ...a), [name, args]);
const picture = (width, height) => page.evaluate(([w, h]) => T.java.pixels(1, w, h, 0, 0, w, h, new Uint8Array(w * h * 4).fill(255)), [width, height]);
const canvas = () => page.evaluate(() => {
  const c = document.querySelector('.orv-canvas'), box = c.getBoundingClientRect();
  return [c.width, c.height, box.width, box.height, c.parentElement.classList.contains('orv-pixelated')];
});
const screens = () => page.evaluate(() => T.java.received.filter((m) => m.type === 'screen').map((m) => [m.width, m.height, m.scale]));
// Emulated, a new density alone fires no event of the media query's; a real one does. The other width makes it a resize, as zooming is.
let width = 800;
const density = (deviceScaleFactor) => cdp.send('Emulation.setDeviceMetricsOverride', { width: ++width, height: 600, deviceScaleFactor, mobile: false });

before(async () => {
  browser = await open({ deviceScaleFactor: 2 });
  ({ page, cdp } = browser);
});
after(() => browser.close());
beforeEach(async () => {
  await browser.goto();
  await page.waitForFunction(() => window.T);
});

async function start(options) {
  await page.evaluate((o) => T.start(o), options);
  await command('CREATE', 1, 0, 0);
  await command('BOUNDS', 1, 0, 0, 300, 200);
  await command('SHOW', 1, 1);
}

test('Java is told the density, and its picture of that many pixels has the window\'s size', async () => {
  await start();
  assert.deepEqual(await screens(), [[640, 480, 200]]);
  await picture(600, 400);
  assert.deepEqual(await canvas(), [600, 400, 300, 200, false]);
});

test('a program that draws one to one is enlarged, in squares', async () => {
  await start();
  await picture(300, 200);
  assert.deepEqual(await canvas(), [300, 200, 300, 200, true]);
});

test('a picture from before the window grew keeps its scale', async () => {
  await start();
  await picture(600, 400);
  await command('BOUNDS', 1, 0, 0, 500, 350);
  await picture(600, 400);
  assert.deepEqual(await canvas(), [600, 400, 300, 200, false]);
  await picture(1000, 700);
  assert.deepEqual(await canvas(), [1000, 700, 500, 350, false]);
});

test('a window taken to another screen: Java is told once, and draws anew', async () => {
  await start();
  await picture(600, 400);
  await density(1.5);
  await frame();
  await frame();
  assert.deepEqual(await screens(), [[640, 480, 200], [640, 480, 150]]);
  assert.deepEqual((await canvas()).slice(0, 4), [600, 400, 300, 200]);
  await picture(450, 300);
  assert.deepEqual((await canvas()).slice(0, 4), [450, 300, 300, 200]);
  await density(0.5);
  await frame();
  await frame();
  assert.deepEqual((await screens()).at(-1), [640, 480, 100]);
  await density(2);
});

test('a page may ask for fewer pixels than the screen has', async () => {
  await start({ scale: 1 });
  assert.deepEqual(await screens(), [[640, 480, 100]]);
});
