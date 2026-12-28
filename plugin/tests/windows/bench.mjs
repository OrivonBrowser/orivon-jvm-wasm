// SPDX-License-Identifier: MIT
// How fast pictures of a 1280x800 window get through. `node bench.mjs page` times windows.js in Chromium on the pieces a
// stream delivers, paced by PRESENTED; `node bench.mjs host <fake_java.wasm>` times wasm_display.c on the host writing to
// a page that answers at once. Run either under `taskset -c 0` for one core.
import { open } from './browser.mjs';

const [what, file] = process.argv.slice(2);
const W = 1280, H = 800, FRAMES = 300;

if (what === 'page') {
  const browser = await open({ viewport: { width: W, height: H } });
  await browser.goto();
  await browser.page.addStyleTag({ url: `${browser.origin}/tests/windows/bench.css` });
  await browser.page.waitForFunction(() => window.T);
  for (const [name, w, h] of [['full', W, H], ['small', 200, 100]]) {
    const result = await browser.page.evaluate(async ([W, H, w, h, frames]) => {
      const { pixelBytes } = await import('/demo/stand-in.js');
      T.shown?.close();
      T.start();
      const c = (op, ...args) => T.java.command(T.OPS[op], ...args);
      c('CREATE', 1, 0, 0);
      c('BOUNDS', 1, 0, 0, W, H);
      c('SHOW', 1, 1);
      const made = [0, 1].map((n) => pixelBytes(1, W, H, 0, 0, w, h, new Uint8Array(w * h * 4).fill(100 + n * 100)));
      let busy = 0, count = 0, began = 0;
      // Pieces of 64 KiB, as a pipe delivers them.
      const feed = () => {
        const bytes = made[count % 2], t = performance.now();
        for (let at = 0; at < bytes.length; at += 65536) T.java.emit('data', bytes.subarray(at, at + 65536));
        busy += performance.now() - t;
      };
      return new Promise((resolve) => {
        T.java.onMessage = (m) => {
          if (m.type !== 'presented') return;
          if (count === 0) began = performance.now();
          if (++count > frames) return resolve({ fps: frames / ((performance.now() - began) / 1000), ms: busy / count });
          feed();
        };
        feed();
      });
    }, [W, H, w, h, FRAMES]);
    console.log(`page ${name} ${w}x${h} of ${W}x${H}: ${result.fps.toFixed(1)} pictures a second, ${result.ms.toFixed(2)} ms each to read and draw`);
  }
  await browser.close();
} else if (what === 'host') {
  const { runOnHost } = await import('./host.mjs');
  const { createReader, presentedMessage, screenMessage } = await import('../../runtime/windows-wire.js');
  for (const size of ['full', 'small']) {
    const java = await runOnHost(file, ['bench', String(FRAMES), size]);
    let buffer = new Uint8Array(W * H * 4);
    const reader = createReader({
      command() {},
      pixelBuffer: ({ w, h }) => buffer.subarray(0, w * h * 4),
      pixels: ({ window }) => java.stream.write(presentedMessage(window)),
    });
    java.stream.on('data', (chunk) => reader.push(chunk));
    java.stream.write(screenMessage(W, H));
    const result = await java.ended;
    console.log(result.stdout);
  }
} else {
  console.error('usage: node bench.mjs page | host <fake_java.wasm>');
  process.exit(64);
}
