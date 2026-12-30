// best-of.mjs <n> <ops|programs> <regex> [options]: two builds in turn, the best of n each: what else a machine does only ever makes a run slower.
// JAVA_NEW and JAVA_OLD are commands: tests/java.sh with JAVA_ROOT set to a folder that holds that build and, in classes/, what tests/bench/run.js compiled.
import { spawnSync } from 'node:child_process'
const [n, group, only, props = ''] = process.argv.slice(2); const all = {}
for (let i = 0; i < Number(n); i++) for (const e of i % 2 ? ['old', 'new'] : ['new', 'old']) {
  const r = spawnSync(process.env[e === "new" ? "JAVA_NEW" : "JAVA_OLD"], ['-XX:+UseSerialGC', '-Xmx512m', ...props.split(' ').filter(Boolean), '-cp', '/classes', 'Bench', group, '1', only], { encoding: 'utf8' })
  for (const l of r.stdout.split('\n')) { const m = l.match(/^BENCH (\S+) \S+ (\S+) (\S+)/); if (m) ((all[m[1]] ??= { new: [], old: [] })[e]).push(Number(m[3])) }
}
for (const [k, v] of Object.entries(all)) { const a = Math.min(...v.new), b = Math.min(...v.old), s = (x) => [...x].sort((p, q) => p - q).slice(0, 3).join('/'); console.log(k.padEnd(24), 'new', a, 'old', b, `new is ${((a / b - 1) * 100).toFixed(1)}% slower`, `best three: ${s(v.new)} | ${s(v.old)}`) }
