// The disk full, and the site's own limit reached: what a program is told, that no file is damaged, and that it goes on once there is room.
// SMALL is a folder on a small file system (tmpfs of 700 MB) for the first: the browser's profile lies there.
import { cpSync, mkdtempSync, readFileSync, statfsSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { Browser, finish, test } from './tab.mjs'
const good = (s) => /java\.\S+Exception: /.test(s.out) && /damaged 0/.test(s.out) && /after room was made: 1048576/.test(s.out) && s.code === 0
await test('a full disk', async () => {
  const b = await Browser.start({ profileParent: process.env.SMALL ?? process.argv[2] })
  const tab = await b.go(`${await b.install('life')}/`), free = () => { const f = statfsSync(b.profile); return Math.round(f.bavail * f.bsize / 2 ** 20) }
  const before = free(), s = await tab.whole('it', 'Limits', ['fill', '/fill', 2000], {}, 300_000), after = free(), again = await tab.whole('again', 'Life', ['hello'])
  await tab.java('long', 'Life', ['write', '/long', 2000]); const long = await tab.ended('long', 200_000), left = await tab.life('size', '/orivon/app/long'), check = await tab.whole('c', 'Life', ['check', '/long']), full = free()
  const starts = await tab.whole('starts', 'Life', ['hello'])
  await b.close(); return { ok: good(s) && again.code === 0 && /No space left/.test(long.err + long.out) && / wrong [01]\n/.test(check.out) && starts.out === 'hello\n', before, after, out: s.out, err: s.err.slice(0, 500), long: long.out.slice(-100) + long.err.slice(0, 300), left, check: check.out, full, starts: starts.out + starts.err.slice(0, 300) }
})
await test('a site with 100 MB of its own', async () => {
  const b = await Browser.start(), dir = mkdtempSync(join(tmpdir(), 'life-site-')); cpSync(join(process.env.SITES, 'life/dist'), dir, { recursive: true })
  const file = join(dir, '.well-known/orivon.json'), manifest = JSON.parse(readFileSync(file, 'utf8')); manifest.capabilities.fs = { quotaBytes: 100 * 2 ** 20 }; writeFileSync(file, JSON.stringify(manifest))
  const tab = await b.go(`${await b.install('life', 'https://java-quota.orivon.test', dir)}/`)
  const s = await tab.whole('it', 'Limits', ['fill', '/fill', 600], {}, 300_000); await b.close()
  return { ok: good(s), out: s.out, err: s.err.slice(0, 500) }
})
finish()
