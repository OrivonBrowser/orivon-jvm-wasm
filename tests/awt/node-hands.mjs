// SPDX-License-Identifier: MIT
// What run.mjs does for a program in Node: a page's messages, for the topmost window under the pointer, or the one the button went down in.
import { KIND, eventMessage } from '../../plugin/runtime/windows-wire.js'
import { MOD, keyChar, keyCode, keyModifiers, typedText } from '../../plugin/runtime/windows-keys.js'

const PRESSED = 501, RELEASED = 502, MOVED = 503, ENTERED = 504, EXITED = 505, DRAGGED = 506
const MASK = [0, MOD.BUTTON1, MOD.BUTTON2, MOD.BUTTON3, MOD.BUTTON4, MOD.BUTTON5]
const LOCKS_KNOWN = 8

export class NodeHands {
  at = [0, 0]
  down = 0
  captured = null

  constructor (desk) { this.desk = desk }

  under ([x, y]) {
    return [...this.desk.windows.values()].filter((w) => w.visible && !(w.state & 1) && x >= w.x && y >= w.y && x < w.x + w.width && y < w.y + w.height).at(-1)
  }

  tell (w, id, button, modifiers, clicks = 0) {
    this.desk.send(eventMessage([KIND.MOUSE, w.id, id, button, this.at[0] - w.x, this.at[1] - w.y, modifiers, clicks, id === PRESSED && button === 3 ? 1 : 0, LOCKS_KNOWN]))
  }

  move (x, y) {
    this.at = [Number(x), Number(y)]
    const win = this.captured ?? this.under(this.at), { desk } = this
    if (!this.captured && desk.hovered !== (win?.id ?? null)) {
      if (desk.hovered !== null && desk.windows.has(desk.hovered)) this.tell(desk.windows.get(desk.hovered), EXITED, 0, 0)
      if (win) this.tell(win, ENTERED, 0, 0)
      desk.hovered = win?.id ?? null
    }
    if (win) this.tell(win, this.down ? DRAGGED : MOVED, this.down, MASK[this.down])
  }

  press (button, clicks = 1) {
    this.captured = this.under(this.at)
    this.down = Number(button)
    if (this.captured) this.tell(this.captured, PRESSED, this.down, MASK[this.down], clicks)
  }

  release (button, clicks = 1) {
    if (this.captured) this.tell(this.captured, RELEASED, Number(button), 0, clicks)
    this.captured = null
    this.down = 0
    this.move(...this.at)
  }

  double () { for (const clicks of [1, 2]) { this.press(1, clicks); this.release(1, clicks) } }

  wheel (notches) {
    const w = this.under(this.at), step = Math.sign(notches)
    for (let i = 0; i < Math.abs(notches); i++) this.desk.send(eventMessage([KIND.WHEEL, w.id, this.at[0] - w.x, this.at[1] - w.y, 0, step * 100]))
  }

  key (...names) {
    const held = {}, codes = { Space: 'Space', Control: 'ControlLeft', Shift: 'ShiftLeft', Alt: 'AltLeft' }
    const one = (name, id) => {
      if (['Control', 'Shift', 'Alt'].includes(name)) held[name] = id === 401
      const key = name === 'Space' ? ' ' : held.Shift && name.length === 1 ? name.toUpperCase() : name
      const code = codes[name] ?? (/^[a-z]$/.test(name) ? `Key${name.toUpperCase()}` : /^[0-9]$/.test(name) ? `Digit${name}` : name)
      const event = { key, code, location: 0, shiftKey: !!held.Shift, ctrlKey: !!held.Control, altKey: !!held.Alt, metaKey: false }
      const modifiers = keyModifiers(event), number = keyCode(event), char = keyChar(event, number, modifiers), win = this.desk.active
      if (!win) return
      this.desk.send(eventMessage([KIND.KEY, win.id, id, number, char, modifiers, 1, LOCKS_KNOWN]))
      const text = id === 401 && typedText(event, char, modifiers)
      if (text) this.desk.send(eventMessage([KIND.TYPED, win.id], text))
    }
    for (const name of names) one(name, 401)
    for (const name of names.reverse()) one(name, 402)
  }

  colour (x, y) {
    const w = this.under([Number(x), Number(y)]), { pixels } = w, at = ((y - w.y) * pixels.width + (x - w.x)) * 4
    return Buffer.from(pixels.rgba.slice(at, at + 3)).toString('hex')
  }
}
