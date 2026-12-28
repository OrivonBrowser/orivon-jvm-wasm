// A screen of two pixels to one of the page's: the letters and lines have twice the pixels, and everything is where it was.
export const main = 'Form'
export const screen = { width: 1000, height: 700, scale: 200 }
export async function steps (desk, java) {
  const form = await desk.window('Form')
  await desk.type('Dense')
  await desk.picture(form, 'dense')
  await desk.click(form, 247, 66)
  await java.printed('added Dense')
  await desk.click(form, 20, 38)
  await desk.picture(form, 'dense-menu')
  await desk.key('Escape')
  await desk.key('Escape')
  if (desk.resize) {
    // The window is taken to a screen of another density, and back to one like the first test's.
    desk.resize(1000, 700, 150)
    await desk.picture(form, 'dense-150')
    desk.resize(1000, 700, 100)
    await desk.picture(form, 'dense-100')
  }
  await desk.close(form)
  await java.exited(0)
}
