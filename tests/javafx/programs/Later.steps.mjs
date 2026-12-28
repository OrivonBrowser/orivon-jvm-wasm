// Each piece of work and each window that another thread hands to JavaFX's is run, shown and drawn: none is lost.
// JavaFX's thread looks for work by itself once a minute, which would hide a wake-up that got lost: hence half a minute.
const LIMIT = 30
export const seconds = 100

export async function steps (desk, java) {
  await desk.window('Later')
  await desk.until(() => /every piece|was not run/.test(java.output()), 'the end of the pieces', 100)
  if (!java.output().includes('every piece was run')) throw new Error('a piece of work was lost')
  for (let round = 1; round <= 25; round++) {
    const dialog = await desk.window(`Dialog ${round}`, LIMIT)
    const second = await desk.window(`Second ${round}`, LIMIT)
    await desk.close(second)
    await desk.closed(second, LIMIT)
    await desk.closed(dialog, LIMIT)
    await java.printed(`round ${round}`, LIMIT)
  }
  await java.exited(0)
}
