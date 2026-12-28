// SPDX-License-Identifier: MIT
// A headless Chromium with the harness page, served with the policy the runtime has to work under: scripts and styles
// from the site alone. PLAYWRIGHT names a playwright module where none is installed beside this repository.
import { execFileSync } from 'node:child_process';
import { readFile } from 'node:fs/promises';
import { createServer } from 'node:http';
import { createRequire } from 'node:module';
import { extname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

export const root = fileURLToPath(new URL('../../', import.meta.url)); // plugin/
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css' };
export const POLICY = "default-src 'none'; script-src 'self'; style-src 'self'";

function playwright() {
  const require = createRequire(import.meta.url);
  for (const from of [process.env.PLAYWRIGHT, 'playwright']) {
    try {
      if (from) return require(from);
    } catch (error) {
      if (error.code !== 'MODULE_NOT_FOUND') throw error;
    }
  }
  return require(join(execFileSync('npm', ['root', '-g'], { encoding: 'utf8' }).trim(), 'playwright'));
}

export async function open(options = {}) {
  const server = createServer(async (request, response) => {
    const path = join(root, new URL(request.url, 'http://x').pathname);
    try {
      if (!path.startsWith(root)) throw new Error('outside');
      const body = await readFile(path);
      response.writeHead(200, { 'content-type': TYPES[extname(path)] ?? 'application/octet-stream', 'content-security-policy': POLICY });
      response.end(body);
    } catch {
      response.writeHead(404).end();
    }
  });
  await new Promise((r) => server.listen(0, '127.0.0.1', r));
  const browser = await playwright().chromium.launch({ headless: true });
  const context = await browser.newContext({ viewport: { width: 800, height: 600 }, permissions: ['clipboard-read', 'clipboard-write'], ...options });
  const page = await context.newPage();
  const faults = [];
  page.on('pageerror', (error) => faults.push(String(error.stack ?? error)));
  page.on('console', (message) => {
    if (message.type() === 'error') faults.push(message.text());
  });
  const origin = `http://127.0.0.1:${server.address().port}`;
  return {
    browser, context, page, faults, origin,
    cdp: await context.newCDPSession(page),
    goto: (path = 'tests/windows/harness.html') => page.goto(`${origin}/${path}`),
    async close() {
      await browser.close();
      server.close();
    },
  };
}
