// A file being written when the program ends: in place (what is there is the beginning, block by block) and aside and renamed (the old one whole, or the new one).
// Then the same site in three tabs on one file, with FileLock and with O_APPEND.
import { Browser, finish, sleep, test, until } from './tab.mjs'
let b = await Browser.start()
let origin = await b.install('life')
const OLD = 7, NEW = 300
const parse = (text) => { const m = /of (-?\d+): (\d+) bytes, blocks right (\d+), wrong (\d+)/.exec(text); return m === null ? { text } : { of: Number(m[1]), bytes: Number(m[2]), right: Number(m[3]), wrong: Number(m[4]) } }

/** How the program, its page or the browser ends while the file grows; the tab to look from afterwards. */
const WAYS = {
  exit: async (t, name) => { await t.ended(name); return t },
  'kill SIGTERM': async (t, name) => { await t.life('kill', name, 'SIGTERM'); await t.ended(name); return t },
  'kill SIGKILL': async (t, name) => { await t.life('kill', name, 'SIGKILL'); await t.ended(name); return t },
  reload: async (t) => { await t.reload(); return t },
  away: async (t) => { await t.main('loadURL', `${origin}/other.html`); return await b.go(`${origin}/`) },
  close: async (t) => { await t.close(); return await b.go(`${origin}/`, { beside: true }) },
  crash: async (t) => { await t.main('forcefullyCrashRenderer'); await sleep(500); await t.main('loadURL', `${origin}/`); await sleep(300); await t.ready(); return t },
  'browser closed': async () => { await b.close({ keepProfile: true }); b = await Browser.start({ reuseProfile: b.profile }); origin = await b.install('life'); return await b.go(`${origin}/`, { beside: true }) },
  'browser killed': async () => {
    // As a power button would not, but as a crash of the whole browser does.
    const profile = b.profile, pid = b.pid; process.kill(pid, 'SIGKILL'); await sleep(1500)
    await b.close({ keepProfile: true }).catch(() => {}); b = await Browser.start({ reuseProfile: profile }); origin = await b.install('life'); return await b.go(`${origin}/`, { beside: true })
  }
}
await b.go('about:blank', { ready: false }).catch(() => {})
for (const [way, act] of Object.entries(WAYS)) for (const how of ['write', 'replace']) {
  await test(`${how} ended by ${way}`, async () => {
    let t = await b.go(`${origin}/`, { beside: true })
    const before = await t.whole('old', 'Life', ['write', '/f', OLD]); if (!before.out.includes(`whole ${OLD}`)) throw new Error(JSON.stringify(before))
    if (way === 'exit') await t.java('w', 'Life', ['busyexit', 'exit', '/f']); else { await t.java('w', 'Life', [how, '/f', NEW]); await t.says('w', 'written 48') }
    t = await act(t, 'w')
    const seen = await t.whole('c', 'Life', ['check', '/f']), got = parse(seen.out), page = await t.life('size', '/orivon/app/f'), left = await t.life('size', '/orivon/app/f.new')
    // And the file can be written at once again.
    const again = await t.whole('again', 'Life', [how, '/f', 9]), last = parse((await t.whole('c2', 'Life', ['check', '/f'])).out)
    await t.close()
    const ok = how === 'replace' && way !== 'exit' ? (got.of === OLD && got.right === OLD && got.wrong === 0) || (got.of === NEW && got.right === NEW && got.wrong === 0) : got.wrong <= (got.bytes % (1 << 20) === 0 ? 0 : 1) && (got.of !== OLD)
    return { ok: ok && got.bytes === page && last.of === 9 && last.right === 9, got, page, left, again: again.out, last, err: seen.err + again.err }
  })
}

const tabs = async (count) => { const all = []; for (let i = 0; i < count; i++) all.push(await b.go(`${origin}/`, { beside: true })); return all }
await test('three tabs raise one number, each time under a FileLock', async () => {
  const all = await tabs(3), times = 300
  for (const [i, t] of all.entries()) await t.java('l', 'Life', ['lock', '/count', times, `tab${i}`])
  const ends = []; for (const t of all) ends.push(await t.ended('l', 240_000))
  const last = Math.max(...ends.map(({ out }) => Number(/last (\d+)/.exec(out)?.[1])))
  for (const t of all) await t.close()
  return { ok: last === 3 * times && ends.every(({ code }) => code === 0), last, out: ends.map(({ out, err, ended }) => `${out} ${err.slice(0, 300)} ${ended}`) }
})
await test('three programs in one page raise one number under a FileLock', async () => {
  const [t] = await tabs(1), times = 300
  for (let i = 0; i < 3; i++) await t.java(`l${i}`, 'Life', ['lock', '/count1', times, `p${i}`])
  const ends = []; for (let i = 0; i < 3; i++) ends.push(await t.ended(`l${i}`, 240_000))
  await t.close()
  const last = Math.max(...ends.map(({ out }) => Number(/last (\d+)/.exec(out)?.[1])))
  return { ok: last === 3 * times, last, out: ends.map(({ out, err, ended }) => `${out} ${err.slice(0, 300)} ${ended}`) }
})
await test('a tab closed while it holds the lock gives it back', async () => {
  const [one, two] = await tabs(2)
  await one.java('l', 'Life', ['lock', '/count2', 100_000, 'one']); await until(async () => await two.life('size', '/orivon/app/count2') === 8); await sleep(1500); await one.close()
  const s = await two.whole('l', 'Life', ['lock', '/count2', 100, 'two'], {}, 40_000); await two.close()
  return { ok: s.code === 0 && s.out.includes('two done') && Number(/last (\d+)/.exec(s.out)[1]) > 100, out: s.out, err: s.err, ended: s.ended }
})
for (const [what, count] of [['three tabs', 3], ['three programs of one page', 1]]) {
  await test(`${what} append to one file`, async () => {
    const all = await tabs(count), file = `/log${count}`, runs = [0, 1, 2].map((i) => [all[i % all.length], `a${i}`])
    for (const [t, name] of runs) await t.java(name, 'Life', ['append', file, 2000, name])
    for (const [t, name] of runs) await t.ended(name)
    const lines = String(await all[0].life('read', `/orivon/app${file}`)).split('\n').slice(0, -1), good = new Set(lines.filter((line) => /^a\d:\d+:x{50}$/.test(line)))
    for (const t of all) await t.close()
    return { ok: good.size === 6000 && lines.length === 6000, lines: lines.length, whole: good.size, odd: lines.filter((line) => !good.has(line)).slice(0, 3).map((line) => line.slice(0, 100)) }
  })
}
await b.close(); finish()
