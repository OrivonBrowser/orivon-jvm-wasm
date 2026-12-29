// SPDX-License-Identifier: MIT
// What run.mjs does for a program in a tab: the browser's own mouse and keyboard, over the element that is Java's screen.
const BUTTONS = [undefined, 'left', 'middle', 'right'], BITS = [0, 1, 4, 2, 8, 16]

export class TabHands {
  down = 0
  constructor (page) { this.page = page }

  async move (x, y) { this.at = [Number(x), Number(y)]; await this.page.mouse.move(Number(x), Number(y)) }
  async press (button) { this.down |= BITS[button];  if (BUTTONS[button]) await this.page.mouse.down({ button: BUTTONS[button] }); else await this.extra('mousePressed', button) }
  async release (button) { this.down &= ~BITS[button];  if (BUTTONS[button]) await this.page.mouse.up({ button: BUTTONS[button] }); else await this.extra('mouseReleased', button) }

  /** The buttons back (4) and forward (5), which Playwright's mouse does not have. */
  async extra (type, button) {
    this.session ??= await this.page.context().newCDPSession(this.page)
    await this.session.send('Input.dispatchMouseEvent', { type, x: this.at[0], y: this.at[1], button: BITS[button] === 8 ? 'back' : 'forward', buttons: this.down, clickCount: 1 })
  }

  async double () {
    for (const clickCount of [1, 2]) { await this.page.mouse.down({ clickCount }); await this.page.mouse.up({ clickCount }) }
  }

  async wheel (notches) { for (let i = 0; i < Math.abs(notches); i++) await this.page.mouse.wheel(0, Math.sign(notches) * 100) }

  async key (...names) {
    for (const name of names) await this.page.keyboard.down(name)
    for (const name of names.reverse()) await this.page.keyboard.up(name)
  }

  /** Of the topmost window's picture there. */
  async colour (x, y) {
    return await this.page.evaluate(([x, y]) => {
      const canvas = document.elementsFromPoint(x, y).find((each) => each instanceof HTMLCanvasElement), box = canvas.getBoundingClientRect()
      const [r, g, b] = canvas.getContext('2d').getImageData((x - box.left) * canvas.width / box.width, (y - box.top) * canvas.height / box.height, 1, 1).data
      return [r, g, b].map((v) => v.toString(16).padStart(2, '0')).join('')
    }, [Number(x), Number(y)])
  }
}
