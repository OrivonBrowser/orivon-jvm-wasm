// Every way a program hangs against every way it is ended: kill() from the page beside desktop Java, then reload, another page, close and a crash of the renderer.
import { Browser, quiet, finish, open, sleep, test, until } from './tab.mjs'
import { desktop } from './desktop.mjs'

const KINDS = ['loop', 'loop interpreted', 'allocation', 'native', 'threads', 'monitor', 'deadlock', 'sleep', 'accept', 'stdin', 'hook', 'output']
const of = (kind) => [['hung', kind.split(' ')[0]], kind.endsWith('interpreted') ? { vm: ['-XX:-UseWasmJIT'] } : {}, kind === 'hook' ? 'endless hook' : 'hanging in']
const b = await Browser.start()
const origin = await b.install('life')
let tab = await b.go(`${origin}/`)
await tab.whole('warm', 'Life', ['hello'])
let n = 0

for (const signal of ['SIGTERM', 'SIGINT', 'SIGHUP', 'SIGKILL', 'SIGQUIT']) {
  for (const kind of KINDS) {
    await test(`kill ${signal}: ${kind}`, async () => {
      const [args, options, after] = of(kind), name = `k${++n}`
      const want = await desktop('Life', args, { after, signal })
      const pid = await tab.pid()
      await tab.java(name, 'Life', args, options); await tab.says(name, after); await sleep(700)
      const began = Date.now(), sent = await tab.life('kill', name, signal), got = await tab.ended(name, 9000), took = Date.now() - began
      const never = got.ended === undefined
      if (never) { await tab.life('kill', name, 'SIGKILL'); await tab.ended(name, 9000) }
      const after9 = await tab.state(name); 
      const cpu = await quiet(pid)
      const said = (text) => /Full thread dump/.test(text)
      return { ok: sent === true && never === (want.never ?? false) && (never || (got.code === want.code && got.signal === want.signal)) && after9.ended !== undefined && cpu < 3000 && said(got.out + got.err) === want.dump, took, code: got.code, signal: got.signal, never, want: { code: want.code, signal: want.signal, never: want.never }, quietAfter: cpu, events: after9.events, err: got.err.slice(0, 200), dump: said(got.out + got.err) }
    })
  }
}

const WAYS = {
  async reload () { await tab.reload(); return await tab.pid() },
  async away () { await tab.run('void (location.href = "other.html")'); await until(async () => await tab.run('document.getElementById("other") !== null').catch(() => false)); return await tab.pid() },
  async crash () { await tab.main('forcefullyCrashRenderer'); await sleep(1000); return undefined },
  async close () { const pid = await tab.pid(); await tab.close(); await until(async () => !b.processes().some((one) => one.pid === pid), 10_000); return b.processes().some((one) => one.pid === pid) ? pid : undefined }
}
const keep = await b.go('about:blank', { beside: true, ready: false }).catch(() => undefined)
for (const [way, act] of Object.entries(WAYS)) {
  for (const kind of [...KINDS, 'serve', 'second serve', 'second loop']) {
    await test(`${way}: ${kind}`, async () => {
      tab = await b.go(`${origin}/`, { beside: true })
      const pid = await tab.pid(), port = 27710, idle = await tab.memory()
      const [args, options, after] = kind === 'serve' ? [['serve', port], {}, 'listening'] : kind === 'second serve' ? [['second', 'serve', port], {}, 'second: listening'] : kind === 'second loop' ? [['second', 'hung', 'loop'], {}, 'second: hanging'] : of(kind)
      await tab.java('it', 'Life', args, options); await tab.says('it', after); await sleep(500)
      const listened = kind.endsWith('serve') ? await open(port) : undefined
      const began = Date.now(), left = await act(), took = Date.now() - began
      const closed = kind.endsWith('serve') ? await until(async () => !(await open(port)), 10_000) : undefined, closedAfter = Date.now() - began
      const cpu = left === undefined ? 0 : await quiet(left), now = left === undefined ? undefined : b.processes().find((one) => one.pid === left)
      // At once again, in the same tab where it lives.
      let again = 'not tried'
      if (way === 'reload') again = (await tab.whole('again', 'Life', ['hello'])).out
      else if (way !== 'close') { await tab.main('loadURL', `${origin}/`); await sleep(300); await tab.ready(); again = (await tab.whole('again', 'Life', ['hello'])).out }
      if (way !== 'close') await tab.close()
      return { ok: cpu < 3000 && listened !== false && closed !== false && (again === 'hello\n' || way === 'close'), took, quietAfter: cpu, pidSame: pid === left, threads: [idle.threads, now?.threads], pss: [idle.pss, now?.pss], listened, closed, closedAfter, again }
    })
  }
}
await b.close(); finish()
