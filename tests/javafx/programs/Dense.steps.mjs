// As the Swing test of this name: JavaFX on a screen of two pixels to one of the page's, then on one of another density.
export const main = 'Desk'
export const screen = { width: 1000, height: 700, scale: 200 }
export async function steps (desk, java) {
  const stage = await desk.window('Desk')
  await desk.click(stage, 222, 46)
  await desk.picture(stage, 'dense-drawing')
  await desk.click(stage, 160, 46)
  await desk.picture(stage, 'dense-chart')
  if (desk.resize) {
    desk.resize(1000, 700, 125)
    await desk.picture(stage, 'dense-chart-125')
  }
  await desk.close(stage)
  await java.exited(0)
}
