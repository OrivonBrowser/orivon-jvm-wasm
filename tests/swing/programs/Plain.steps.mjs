// A dense screen, and a program told to draw one pixel for each of the page's all the same.
export const main = 'Form'
export const vm = ['-Dsun.java2d.uiScale.enabled=false']
export const screen = { width: 1000, height: 700, scale: 200 }
export async function steps (desk, java) {
  const form = await desk.window('Form')
  await desk.picture(form, 'form')
  await desk.close(form)
  await java.exited(0)
}
