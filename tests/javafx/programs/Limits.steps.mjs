export async function steps (desk, java) {
  const stage = await desk.window('Limits')
  await java.printed('3D false')
  await java.printed('robot at true')
  await java.printed('pressed')
  if (!java.output().includes('document java.lang.UnsupportedOperationException')) throw new Error('showDocument')
  await desk.drag(stage, [20, 36], [30, 74], 8)
  await java.printed('dropped carried')
  await java.printed('done COPY')
  await desk.close(stage)
  await java.exited(0)
}
