// The browser of tests/tab: Orivon from its own checkout ($ORIVON, built for its end-to-end runs), started as its own tests start
// it, with sites that ship a Java. Needs nothing of its own: everything is imported from that checkout.
import { createHash } from 'node:crypto'
import { createReadStream, existsSync, readFileSync, readdirSync, renameSync, statSync, writeFileSync } from 'node:fs'
import { createRequire, registerHooks } from 'node:module'
import { join, relative, sep } from 'node:path'
import { pathToFileURL, fileURLToPath } from 'node:url'
import { gzipSync } from 'node:zlib'

/** The folder of a site where a plugin of the SDK puts Java. */
const DIST = '/orivon-plugins/orivon-jvm-wasm/'
const HOME = '/usr/lib/jvm/orivon'
const TITLE = 'java in a tab'

const PORTS = ['1024-65535']
const LOOPBACK = ['localhost:*', '127.0.0.1:*', '[::1]:*']
/** What a test may need: loopback by TCP and UDP both ways, servers on every address, multicast, and files with no limit. */
const CAPABILITIES = {
  fs: {},
  net: { tcp: { connect: LOOPBACK, listen: { local: PORTS, network: PORTS } }, udp: { send: LOOPBACK, bind: { local: PORTS, network: PORTS }, discovery: true } }
}
const GRANTS = [
  { capability: 'tcp.connect', patterns: LOOPBACK }, { capability: 'tcp.listen.local', patterns: PORTS }, { capability: 'tcp.listen.network', patterns: PORTS },
  { capability: 'udp.send', patterns: LOOPBACK }, { capability: 'udp.bind.local', patterns: PORTS }, { capability: 'udp.bind.network', patterns: PORTS },
  { capability: 'udp.discovery', patterns: [] }
]

/** Lets Node import the browser's own TypeScript, which names its files `.js`. */
function readTypeScript (orivon) {
  const { transformSync } = createRequire(join(orivon, 'package.json'))('esbuild')
  registerHooks({
    resolve (specifier, context, next) {
      try {
        const found = next(specifier, context)
        // Its build takes a JSON file by a plain import, which Node asks a word for.
        return found.url.endsWith('.json') && context.conditions.includes('import') && context.importAttributes?.type !== 'json' ? { ...found, url: `${found.url}?plain`, format: 'module' } : found
      } catch (error) {
        if (!specifier.endsWith('.js')) throw error
        return next(`${specifier.slice(0, -3)}.ts`, context)
      }
    },
    load (url, context, next) {
      const path = url.split('?')[0]
      if (path.endsWith('.ts')) return { format: 'module', shortCircuit: true, source: transformSync(readFileSync(fileURLToPath(path), 'utf8'), { loader: 'ts', format: 'esm', target: 'node22', sourcefile: fileURLToPath(path) }).code }
      if (url.endsWith('.json?plain')) return { format: 'module', shortCircuit: true, source: `export default ${readFileSync(fileURLToPath(path), 'utf8')}` }
      return next(url, context)
    }
  })
}

const hashOf = (bytes) => createHash('sha256').update(bytes).digest('hex')
const known = new Map()
/** The hash of a file, read again only when its size or time changed. */
export async function fileHash (path) {
  const { size, mtimeMs, ino } = statSync(path)
  const stamp = `${size} ${mtimeMs} ${ino}`
  const found = known.get(path)
  if (found?.stamp === stamp) return found.sha256
  const hash = createHash('sha256')
  for await (const part of createReadStream(path)) hash.update(part)
  const sha256 = hash.digest('hex')
  known.set(path, { stamp, sha256 })
  return sha256
}

const filesIn = (folder) => readdirSync(folder, { recursive: true, withFileTypes: true }).filter((entry) => entry.isFile()).map((entry) => join(entry.parentPath, entry.name))

/** What a site ships of a Java: `java` for the page, and where each address of the site comes from. */
export async function javaFiles ({ wasm, image, helper }, spool, most) {
  const served = new Map()
  const program = { url: `${DIST}java.wasm`, sha256: await fileHash(wasm) }
  served.set(program.url, { path: wasm, sha256: program.sha256 })
  const files = []
  for (const path of filesIn(image)) {
    const name = relative(image, path).split(sep).join('/')
    if (name === 'bin/java' || name === 'lib/jspawnhelper') continue
    const sha256 = await fileHash(path)
    const file = { path: `${HOME}/${name}`, url: `${DIST}jdk/${name}`, sha256 }
    if (statSync(path).size > most) {
      // A site's file may not be this large, so it is shipped packed and the page unpacks it.
      const packed = join(spool, `${sha256}.gz`)
      if (!existsSync(packed)) { writeFileSync(`${packed}.new`, gzipSync(readFileSync(path), { level: 6 })); renameSync(`${packed}.new`, packed) }
      served.set(`${file.url}.gz`, { path: packed, sha256: await fileHash(packed) })
      files.push({ ...file, url: `${file.url}.gz`, gzip: true })
      continue
    }
    served.set(file.url, { path, sha256 })
    files.push(file)
  }
  if (helper !== undefined && existsSync(helper)) {
    const sha256 = await fileHash(helper)
    served.set(`${DIST}jspawnhelper.wasm`, { path: helper, sha256 })
    files.push({ path: `${HOME}/lib/jspawnhelper`, url: `${DIST}jspawnhelper.wasm`, sha256 })
  }
  files.sort((a, b) => a.path < b.path ? -1 : 1)
  const key = hashOf(JSON.stringify([program, files])).slice(0, 12)
  return { key, java: { home: HOME, program, files }, served }
}

/** The browser, and what serve.mjs does with it. */
export async function openBrowser (orivon, spool, log) {
  readTypeScript(orivon)
  // The browser's own tests start it from its checkout's folder, and so do their helpers.
  process.chdir(orivon)
  const from = (path) => import(pathToFileURL(join(orivon, path)).href)
  const [launcher, helpers, { bundleForApp }, { bundleTree, MAX_ASSET_BYTES }, { fromBundleTree }, { nodeLoaderStorage }] = await Promise.all([
    from('test/support/launch-electron.mjs'), from('test/support/smoke-helpers.mjs'), from('test/node-runtime/pinned-app.ts'),
    from('src/broker/policy/bundle-hash.ts'), from('src/broker/policy/pin.ts'), from('src/loader/cache/node-storage.ts')
  ])
  const script = await bundleForApp(fileURLToPath(new URL('./page.js', import.meta.url)))
  const app = await launcher.launchElectron({ appPath: '.', args: [helpers.HERMETIC_RESOLVER], sandbox: process.env.TAB_SANDBOX === '1' })
  const chrome = helpers.findChrome(app)
  const storage = nodeLoaderStorage(launcher.profileDirOf(app))
  const programs = join(orivon, 'node_modules/orivon-shim/src/shim/wasix/programs')

  const bundles = new Map()
  /** The files of a site with this Java, their tree and manifest: the same for each of its origins. */
  async function bundleOf ({ key, served }) {
    let found = bundles.get(key)
    if (found === undefined) {
      const files = {
        '/index.html': Buffer.from(`<!doctype html><html><head><title>${TITLE}</title><script src="/app.js"></script></head><body></body></html>`),
        '/app.js': script
      }
      for (const name of readdirSync(programs)) if (name.endsWith('.gz')) files[`/orivon-programs/${name}`] = readFileSync(join(programs, name))
      for (const [url, { path }] of served) files[url] = readFileSync(path)
      const manifest = {
        orivonApiVersion: 0, id: 'app.orivon.java-in-a-tab', name: TITLE, version: '1.0.0', entry: 'index.html',
        assets: Object.keys(files).map((path) => path.slice(1)).filter((path) => path !== 'index.html'), crossOriginIsolated: true, capabilities: CAPABILITIES
      }
      const entries = [{ path: '/.well-known/orivon.json', content: Buffer.from(JSON.stringify(manifest)) }, ...Object.entries(files).map(([path, content]) => ({ path, content }))]
      found = { manifest, entries: entries.map(({ path, content }) => ({ path, content: new Uint8Array(content) })) }
      found.tree = await bundleTree(found.entries)
      bundles.set(key, found)
    }
    return found
  }

  /** Installs the site with its grants, as the browser's own end-to-end tests do. */
  async function install (origin, site) {
    const { manifest, entries, tree } = await bundleOf(site)
    for (const entry of entries) await storage.writeAsset(origin, entry.path, entry.content)
    await storage.writePin(origin, fromBundleTree(origin, tree.root, tree.assets, manifest.version, 0))
    const done = await app.evaluate(async (_electron, { origin, manifest, grants }) => {
      const { __orivonDevGrant: grant, __orivonDevRegisterServing: register } = globalThis
      if (typeof grant !== 'function' || typeof register !== 'function') return false
      for (const { capability, patterns } of grants) await grant({ origin, manifest, capability, patterns })
      await register(origin)
      return true
    }, { origin, manifest, grants: [{ capability: 'fs', patterns: [] }, ...GRANTS] })
    if (!done) throw new Error('this Orivon is not built for its end-to-end tests: node scripts/build/build-e2e.mjs')
  }

  let last = Promise.resolve()
  /** One hand at a time on the browser's own window. */
  const alone = (work) => { const mine = last.then(work); last = mine.catch(() => {}); return mine }

  /** A new tab that shows the site, by the address bar. */
  const open = (origin, heard) => alone(async () => {
    const before = await helpers.tabIds(chrome)
    await chrome.click('#new-tab')
    if (!await helpers.waitFor(async () => (await helpers.tabIds(chrome)).length === before.length + 1, 20_000)) throw new Error('no new tab came')
    const id = (await helpers.activeTabInfo(chrome)).activeId
    const url = `${origin}/`
    const others = app.windows()
    const see = (page) => { page.on('console', (message) => { heard.console(message) }) }
    app.on('window', see)
    try {
      await chrome.click('#address')
      await chrome.fill('#address', url)
      await chrome.press('#address', 'Enter')
      let page
      const shown = await helpers.waitFor(async () => {
        page = app.windows().find((one) => !others.includes(one) && one.url() === url)
        return page !== undefined
      }, 30_000)
      if (!shown) throw new Error(`no view shows ${url}`)
      await page.waitForFunction(() => globalThis.tabJava !== undefined && document.querySelector('#files') !== null, undefined, { timeout: 30_000 })
      await page.exposeBinding('__tabSay', async (_source, text) => { await heard.said(JSON.parse(text)) })
      page.on('pageerror', (error) => { heard.error(error) })
      page.on('crash', () => { heard.gone('the page crashed') })
      page.on('close', () => { heard.gone('the page was closed') })
      return { id, page, url }
    } catch (error) {
      await chrome.click(`[data-id="${id}"] .close`).catch(() => {})
      throw error
    } finally { app.off('window', see) }
  })

  const close = (tab) => alone(async () => {
    await chrome.click(`[data-id="${tab.id}"] .close`)
    await helpers.waitFor(async () => !(await helpers.tabIds(chrome)).includes(tab.id), 10_000)
  })

  /** Memory of the tab's own process, in MB. */
  const memoryOf = async (url) => await app.evaluate(({ app: electron, webContents }, url) => {
    const pid = webContents.getAllWebContents().find((one) => !one.isDestroyed() && one.getURL() === url)?.getOSProcessId()
    const memory = electron.getAppMetrics().find((one) => one.pid === pid)?.memory
    return memory === undefined ? null : { now: Math.round(memory.workingSetSize / 1024), peak: Math.round(memory.peakWorkingSetSize / 1024) }
  }, url).catch(() => null)

  return {
    app, install, open, close, memoryOf,
    mostBytes: MAX_ASSET_BYTES,
    log: () => launcher.mainOutput(app),
    version: { orivon: await app.evaluate(({ app: electron }) => electron.getVersion()), chrome: await app.evaluate(() => process.versions.chrome) },
    end: async () => { await launcher.closeElectron(app) }
  }
}
