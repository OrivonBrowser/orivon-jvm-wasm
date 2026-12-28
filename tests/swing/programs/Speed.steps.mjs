// Numbers, for a person: nothing here fails for being slow.
export const screen = { width: 1280, height: 800 }
export async function steps (desk, java) {
  for (const name of ['whole', 'part', 'scroll']) {
    await java.printed(`begin ${name}`, 300)
    const before = { ...desk.counts }, began = Date.now()
    await java.printed(`end ${name}`)
    const seconds = (Date.now() - began) / 1000
    if (desk.counts) console.log(`  ${name}: ${((desk.counts.pictures - before.pictures) / seconds).toFixed(1)} pictures a second at the page, ${((desk.counts.bytes - before.bytes) / seconds / 1e6).toFixed(0)} MB a second`)
  }
  await java.exited(0)
  console.log(java.errors().split('\n').filter((l) => / ms each/.test(l)).map((l) => `  ${l}`).join('\n'))
}
