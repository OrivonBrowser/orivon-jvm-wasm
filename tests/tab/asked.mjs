// The arguments client.mjs and save.mjs take: what a program is given, then `--` and Java's own.
export function askedOf (argv) {
  const asked = { root: '', seconds: 0, cwd: '/', site: [], only: [], env: [], log: undefined }
  const words = [...argv]
  while (words.length > 0) {
    const flag = words.shift()
    if (flag === '--') break
    const name = flag.slice(2)
    if (!(name in asked) || words.length === 0) { process.stderr.write(`tests/tab: ${flag}? See the head of client.mjs\n`); process.exit(64) }
    if (Array.isArray(asked[name])) asked[name].push(words.shift()); else asked[name] = words.shift()
  }
  return { asked: { ...asked, env: Object.fromEntries(asked.env.map((one) => [one.slice(0, one.indexOf('=')), one.slice(one.indexOf('=') + 1)])) }, args: words }
}
