// SPDX-License-Identifier: MIT
// Both halves of J2 together: wasm_display.c (with fake_java.c in Java's place) on Orivon's WASIX host, windows.js in
// Chromium, real input in one, what the C functions returned printed by the other. Needs $SHIM, $KIT on the PATH and
// $DESKTOP_JAVA.
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { mkdtempSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { after, before, test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { open } from './browser.mjs';
import { runOnHost } from './host.mjs';

const missing = ['SHIM', 'DESKTOP_JAVA'].filter((name) => !process.env[name]);
const skip = missing.length ? `${missing.join(' and ')} not set` : false;
let wasm, browser;

before(async () => {
  if (skip) return;
  const out = mkdtempSync(join(tmpdir(), 'orv-fake-java-'));
  execFileSync(fileURLToPath(new URL('c/build.sh', import.meta.url)), [out], { stdio: 'pipe' });
  wasm = join(out, 'fake_java.wasm');
  browser = await open();
});
after(() => browser?.close());

async function connect(t, java) {
  t.after(() => java.close());
  const { page } = browser;
  await page.exposeFunction('toJava', (b64) => java.stream.write(Buffer.from(b64, 'base64')));
  await browser.goto();
  await page.waitForFunction(() => window.T);
  await page.evaluate(() => T.bridge());
  java.stream.on('data', (data) => page.evaluate((b64) => T.fromJava(b64), data.toString('base64')).catch(() => {}));
}

async function until(check, what, seconds = 30) {
  for (let i = 0; i < seconds * 20; i++) {
    if (await check()) return;
    await new Promise((r) => setTimeout(r, 50));
  }
  assert.fail(`never ${what}`);
}

test('a program on the host: its window drawn, the input of the page arriving, its end', { skip, timeout: 120000 }, async (t) => {
  const java = await runOnHost(wasm, ['echo']);
  await connect(t, java);
  const { page } = browser;
  const printed = () => java.output().split('\n');
  await until(() => printed().includes('ready'), 'ready');
  assert.equal(printed()[0], 'screen 640 480 at 100');
  assert.ok(printed().includes('refused, then taken soon'), java.output());
  assert.equal(await page.locator('.orv-name').textContent(), 'Echo \u00e9');
  // The second picture's rectangle, by the C program's formula.
  const colour = await page.evaluate(() => [...document.querySelector('.orv-canvas').getContext('2d').getImageData(25, 45, 1, 1).data]);
  assert.deepEqual(colour, [(25 * 7 + 5 * 31) & 255, (45 * 5) & 255, (25 + 45 + 5 * 17) & 255, 255]);

  const before = printed().length;
  const since = () => printed().slice(before).filter(Boolean);
  // The window is at 10,20 of the screen, which is at 20,30.
  await page.mouse.click(20 + 10 + 40, 30 + 20 + 60);
  await page.keyboard.press('a');
  await page.evaluate(() => navigator.clipboard.writeText('pasted \ud83d\ude00'));
  await page.keyboard.press('Control+KeyV');
  await page.getByRole('button', { name: 'Maximise' }).click();
  await until(() => since().includes('event 7 1 6 0 0 0 0 0 0'), 'the maximise');
  const lines = since();
  for (const line of [
    'event 1 1 501 1 40 60 1024 1 0',
    'event 1 1 502 1 40 60 0 1 0',
    'event 3 1 401 65 97 0 1 0 0',
    'event 4 1 0 0 0 0 0 0 0 text 0061',
    'event 3 1 402 65 97 0 1 0 0',
    'event 9 0 0 0 0 0 0 0 0 text 0070 0061 0073 0074 0065 0064 0020 d83d de00',
    'event 10 1 0 0 0 0 0 0 0',
  ]) assert.ok(lines.includes(line), `${line} in:\n${lines.join('\n')}`);
  // The program copied what was pasted: the CLIPBOARD command back.
  assert.equal(await page.evaluate(() => navigator.clipboard.readText()), 'pasted \ud83d\ude00');

  await page.evaluate(() => (document.getElementById('screen').style.width = '500px'));
  await until(() => since().includes('event 8 0 500 480 100 0 0 0 0'), 'the new screen');
  await page.getByRole('button', { name: 'Close' }).click();
  const result = await java.ended;
  assert.equal(result.code, 0);
  assert.ok(result.stdout.endsWith('done\n'), result.stdout);
  await page.evaluate(() => T.javaEnded()).catch(() => {});
  assert.deepEqual(await page.evaluate(() => T.errors), []);
  assert.deepEqual(browser.faults, []);
});

test('without ORIVON_JVM_WINDOWS there are no windows', { skip }, async () => {
  const java = await runOnHost(wasm, ['echo'], ['ORIVON_JVM_WINDOWS=0']);
  assert.equal((await java.ended).stdout, 'headless\n');
});

test('a page that goes away: the program is told and goes on', { skip, timeout: 120000 }, async (t) => {
  const java = await runOnHost(wasm, ['echo']);
  t.after(() => java.close());
  const { screenMessage } = await import('../../runtime/windows-wire.js');
  java.stream.resume();
  java.stream.write(screenMessage(100, 100));
  await until(() => java.output().includes('screen 100 100 at 100'), 'started');
  // It waits for a PRESENTED that now cannot come.
  java.stream.end();
  await until(() => java.output().includes('ready'), 'going on');
  assert.match(java.errors(), /orivon windows: the page has closed/);
});
