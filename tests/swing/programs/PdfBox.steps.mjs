// The debugger of Apache PDFBox: a page drawn with its fonts, and what the page is made of.
export const jar = 'pdfbox-app-3.0.8.jar'
export const args = ['debug', 'page.pdf']
export const screen = { width: 1100, height: 850 }
export const seconds = 100
export const tab = false
// How long the page took to draw, and how many lines the log has, are its last line.
const mask = [[0, 400, 550, 25]]

export async function steps (desk, java) {
  const win = await desk.window('PDF Debugger - /work/page.pdf')
  await desk.picture(win, 'pdfbox', { mask })
  await desk.click(win, 17, 99)
  await desk.quiet(1500, 20)
  await desk.picture(win, 'pdfbox-tree', { mask })
}
