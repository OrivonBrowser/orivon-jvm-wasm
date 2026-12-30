// A built site in headless Chromium, with a stand-in for Orivon: the files of the app in memory (the shim's own, from
// `scripts/wasix-tab/`), the Node `process` an app's tab has (the shim's `installGlobals`, as Orivon's preload runs it),
// the site served as Orivon serves an isolated app. PLAYWRIGHT names the playwright package, SHIM a
// checkout of orivon-shim with its esbuild.
import { createReadStream, existsSync, readFileSync, statSync } from 'node:fs'
import { createServer } from 'node:http'
import { createRequire } from 'node:module'
import { extname, join, normalize } from 'node:path'
import { fileURLToPath } from 'node:url'

const SHIM = process.env.SHIM ?? fileURLToPath(new URL('../../../orivon-shim', import.meta.url))
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json', '.wasm': 'application/wasm' }
const require = createRequire(join(SHIM, 'package.json'))

export function playwright () {
  return createRequire(import.meta.url)(process.env.PLAYWRIGHT ?? 'playwright')
}

/** `grants` is what the person allowed: a browser whose question was refused has none. */
export async function stubScript (grants = [{ capability: 'fs' }]) {
  const esbuild = require('esbuild')
  const built = await esbuild.build({
    stdin: {
      contents: `import { memoryFs } from ${JSON.stringify(join(SHIM, 'scripts/wasix-tab/memory-fs.ts'))}
import { installGlobals, NODE_IDENTITY, VIRTUAL_ROOT, VIRTUAL_TMPDIR } from ${JSON.stringify(join(SHIM, 'src/shim/globals.ts'))}
installGlobals({ root: VIRTUAL_ROOT, tmpdir: VIRTUAL_TMPDIR, node: NODE_IDENTITY }, window)
globalThis.orivon = { version: 1, fs: memoryFs, app: { grants: async () => ${JSON.stringify(grants)}, manifest: async () => (await fetch('.well-known/orivon.json')).json(), sourceRoot: async () => new URL('.', location.href).href } }
`,
      resolveDir: SHIM, loader: 'js'
    },
    bundle: true, write: false, format: 'iife', platform: 'browser', absWorkingDir: SHIM, logLevel: 'error', alias: { 'path/posix': join(SHIM, 'src/shim/polyfills/path.ts') }
  })
  return built.outputFiles[0].text
}

export async function serve (root, { isolated = true } = {}) {
  const server = createServer((request, response) => {
    let path = normalize(decodeURIComponent(new URL(request.url, 'http://x').pathname))
    if (path === '/') path = '/index.html'
    const file = join(root, path)
    const headers = isolated ? { 'Cross-Origin-Opener-Policy': 'same-origin', 'Cross-Origin-Embedder-Policy': 'require-corp' } : {}
    if (!file.startsWith(root) || !existsSync(file) || !statSync(file).isFile()) { response.writeHead(404, headers); response.end(); return }
    response.writeHead(200, { ...headers, 'Content-Type': TYPES[extname(file)] ?? 'application/octet-stream' })
    // The SDK's page for a visitor without Orivon holds the site back; the stand-in is not Orivon, so it is left out.
    if (extname(file) === '.html') { response.end(readFileSync(file, 'utf8').replace(/<script src="\/?orivon-gate\/[^"]*"[^>]*><\/script>/g, '')); return }
    createReadStream(file).pipe(response)
  })
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve))
  return { url: `http://127.0.0.1:${String(server.address().port)}/`, close: () => { server.close(); server.closeAllConnections() } }
}

/** The built site of `root`, open in a new page: `{ page, lines, close }`, `lines` the console's. */
export async function open (root, { allowed = true, orivon = true } = {}) {
  // Orivon isolates a site only once the person allowed what it asks.
  const server = await serve(root, { isolated: allowed })
  const browser = await playwright().chromium.launch()
  const context = await browser.newContext()
  const page = await context.newPage()
  const lines = []
  page.on('console', (message) => lines.push(`${message.type()}: ${message.text()}`))
  page.on('pageerror', (error) => lines.push(`pageerror: ${error.stack}`))
  // Of the context: a second tab of the site has it too.
  if (orivon) await context.addInitScript({ content: await stubScript(allowed ? undefined : []) })
  await page.goto(server.url)
  return { page, lines, close: async () => { await browser.close(); server.close() } }
}
