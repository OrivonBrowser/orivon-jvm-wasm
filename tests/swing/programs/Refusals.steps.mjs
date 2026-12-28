import { readFileSync, writeFileSync } from 'node:fs'

const file = new URL('Refusals.expected', import.meta.url)
// These lines are ours to choose, so no desktop gives them: --record writes them, and they are read before they are kept.
export async function steps (desk, java) {
  await java.exited(0, 120)
  if (desk.record) return writeFileSync(file, java.output())
  if (java.output() !== readFileSync(file, 'utf8')) throw new Error('the answers changed')
}
