#!/usr/bin/env node
// Says whether an I2P router works: its console counts peers and tunnels, and one .i2p page comes through its HTTP proxy.
//
//   node proof.mjs --site <url of an .i2p page> [--expect <text it holds>] [--console http://127.0.0.1:7657]
//                  [--proxy 127.0.0.1:4444] [--min-known 3] [--wait 600]
//
// Exit 0 when all of it holds, 1 when --wait seconds pass without. On the real network use --min-known 50 and a site of it
// (http://i2p-projekt.i2p/); on testnet.py the address it prints and --expect "orivon-jvm i2p testnet page".
// The console is read as the page it serves in English (config/router.config sets the language).
import http from 'node:http'
import { parseArgs } from 'node:util'

const { values: a } = parseArgs({
  options: {
    site: { type: 'string', default: 'http://i2p-projekt.i2p/' },
    expect: { type: 'string', default: '' },
    console: { type: 'string', default: 'http://127.0.0.1:7657' },
    proxy: { type: 'string', default: '127.0.0.1:4444' },
    'min-known': { type: 'string', default: '3' },
    wait: { type: 'string', default: '600' }
  }
})

const get = (options) => new Promise((resolve, reject) => {
  const req = http.get(options, (res) => {
    let body = ''
    res.setEncoding('utf8')
    res.on('data', (d) => { body += d })
    res.on('end', () => resolve({ status: res.statusCode, headers: res.headers, body }))
    res.on('error', reject)
  })
  req.setTimeout(90_000, () => req.destroy(new Error('no answer in 90 s')))
  req.on('error', reject)
})

async function router () {
  const url = new URL('/tunnels', a.console)
  const page = await get(url)
  if (page.status !== 200) throw new Error(`console: HTTP ${page.status}`)
  const text = page.body.replace(/<[^>]*>/g, ' ').replace(/&[#a-z0-9]+;/gi, ' ').replace(/\s+/g, ' ')
  const count = (label) => Number(new RegExp(`${label}: (\\d+)`).exec(text)?.[1] ?? NaN)
  const n = { known: count('Known'), active: count('Active'), exploratory: count('Exploratory'), client: count('Client') }
  const line = `known ${n.known}, active ${n.active}, exploratory tunnels ${n.exploratory}, client tunnels ${n.client}`
  if (!(n.known >= Number(a['min-known']) && n.active >= 1 && n.exploratory >= 1 && n.client >= 1)) throw new Error(`console: ${line}`)
  return `console: ${line}; X-Frame-Options ${page.headers['x-frame-options'] ?? 'not sent'}`
}

async function site () {
  const [host, port] = a.proxy.split(':')
  const page = await get({ host, port: Number(port), path: a.site, headers: { host: new URL(a.site).host } })
  // A site that sends its visitor on has answered; the router's own error pages are 4xx and 5xx.
  if (page.status < 200 || page.status >= 400) throw new Error(`site: HTTP ${page.status} through the proxy`)
  if (!page.body.includes(a.expect) || page.body.length === 0) throw new Error(`site: the page does not hold "${a.expect}"`)
  return `site: ${a.site} through the proxy, HTTP ${page.status}, ${page.body.length} characters`
}

const deadline = Date.now() + Number(a.wait) * 1000
for (const check of [router, site]) {
  for (;;) {
    try {
      console.log(await check())
      break
    } catch (error) {
      if (Date.now() >= deadline) {
        console.error(`RED ${error.message}`)
        process.exit(1)
      }
      await new Promise((resolve) => setTimeout(resolve, 3000))
    }
  }
}
console.log('GREEN')
