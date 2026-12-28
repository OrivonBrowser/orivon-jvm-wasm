// SPDX-License-Identifier: MIT
// A user in front of a Java program's windows: finds them by their title, presses and types, and looks at what they show.
// Two of them behave alike. NodeDesk speaks INTERFACES J2 itself and needs no browser; ChromeDesk has the page's own
// windows.js in Chromium, with real input, so what passes on both is what a person has. ChromeDesk reads the page alone:
// Java may run beside it in Node (`beside`) or in the page itself (run.mjs --tab).
import { mkdirSync, readFileSync, writeFileSync, existsSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { createReader, eventMessage, presentedMessage, screenMessage, KIND, OP } from '../../plugin/runtime/windows-wire.js'
import { keyChar, keyCode, keyModifiers, typedText, MOD, LOCATION } from '../../plugin/runtime/windows-keys.js'
import { decode, encode } from './png.mjs'

const PRESSED = 501, RELEASED = 502, MOVED = 503, ENTERED = 504, EXITED = 505, DRAGGED = 506
const BUTTON_MASK = [0, MOD.BUTTON1, MOD.BUTTON2, MOD.BUTTON3]
export const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

/** The `code` of a KeyboardEvent, of a keyboard of the United States. */
function codeOf (key) {
  if (/^[a-z]$/i.test(key)) return `Key${key.toUpperCase()}`
  if (/^[0-9]$/.test(key)) return `Digit${key}`
  return { ' ': 'Space', '.': 'Period', ',': 'Comma', '-': 'Minus', '/': 'Slash', ';': 'Semicolon', '=': 'Equal' }[key] ?? key
}

class Desk {
  /** Where pictures are kept; `record`: they are written, for a person to look at, and compared with nothing. */
  constructor ({ pictures, evidence, record = false, seconds = 60 }) {
    Object.assign(this, { pictures, evidence, record, seconds, lastPixels: 0, compared: [] })
  }

  async until (check, what, seconds = this.seconds) {
    const end = Date.now() + seconds * 1000
    for (;;) {
      const found = await check()
      if (found) return found
      if (this.gone) throw new Error(`the program's windows ended before ${what}`)
      if (Date.now() > end) throw new Error(`${what}: not within ${seconds} s. Windows: ${JSON.stringify(await this.list())}`)
      await sleep(30)
    }
  }

  /** The window with this title, once it is shown and has a picture. */
  window (title, seconds) {
    return this.until(async () => (await this.list()).find((w) => w.visible && w.painted && w.title === title), `a window "${title}"`, seconds)
  }

  /** The newest shown window with no title: a menu, a tip, the list of a combo box. */
  popup (seconds) {
    return this.until(async () => (await this.list()).filter((w) => w.visible && w.painted && w.kind !== 1 && w.kind !== 2).at(-1), 'a popup', seconds)
  }

  closed (win, seconds) {
    return this.until(async () => !(await this.list()).some((w) => w.id === win.id && w.visible), `window "${win.title}" closed`, seconds)
  }

  /** Until no pixels have come for so long, from now on, but `atMost` so many seconds. */
  async quiet (ms = 1500, atMost = 60) {
    const now = Date.now()
    await this.until(() => this.lastPixels > 0 && (Date.now() - Math.max(now, this.lastPixels) > ms || Date.now() - now > atMost * 1000), 'a first picture')
  }

  async click (win, x, y, { button = 1, count = 1 } = {}) {
    for (let i = 1; i <= count; i++) await this.press(win, x, y, button, i)
  }

  async type (text) {
    for (const key of text) await this.key(key)
  }

  /**
   * Holds what the window shows to pictures/<name>.png. It may still be drawing: what counts is that it comes to look
   * like that. `mask`: rectangles [x, y, w, h] that change from run to run.
   */
  async picture (win, name, { mask = [], seconds = this.seconds } = {}) {
    const file = join(this.pictures, `${name}.png`)
    const look = async () => {
      const shot = await this.shot(win)
      for (const [x, y, w, h] of mask) {
        for (let row = y; row < Math.min(y + h, shot.height); row++) shot.rgba.fill(128, (row * shot.width + x) * 4, (row * shot.width + Math.min(x + w, shot.width)) * 4)
      }
      return shot
    }
    if (this.record) {
      // What moves by itself, as a caret does, is never still: the test then waits for the moment that was recorded.
      await this.quiet(1500, 6)
      mkdirSync(dirname(file), { recursive: true })
      writeFileSync(file, encode(await look()))
      this.compared.push(`${name} written`)
      return
    }
    if (!existsSync(file)) throw new Error(`no ${file}: record it, and look at it`)
    const wanted = decode(readFileSync(file))
    const end = Date.now() + seconds * 1000
    for (;;) {
      const shot = await look()
      const wrong = difference(wanted, shot)
      if (wrong === null) {
        this.compared.push(name)
        return
      }
      if (Date.now() > end || this.gone) {
        mkdirSync(this.evidence, { recursive: true })
        writeFileSync(join(this.evidence, `${name}.png`), encode(shot))
        throw new Error(`picture ${name}: ${wrong}. What it showed is ${join(this.evidence, `${name}.png`)}`)
      }
      await sleep(100)
    }
  }
}

function difference (wanted, shot) {
  if (wanted.width !== shot.width || wanted.height !== shot.height) return `${shot.width}x${shot.height}, not ${wanted.width}x${wanted.height}`
  let count = 0, first = null
  for (let i = 0; i < wanted.rgba.length; i += 4) {
    if (wanted.rgba[i] !== shot.rgba[i] || wanted.rgba[i + 1] !== shot.rgba[i + 1] || wanted.rgba[i + 2] !== shot.rgba[i + 2]) {
      count++
      first ??= [(i / 4) % shot.width, Math.floor(i / 4 / shot.width)]
    }
  }
  return count === 0 ? null : `${count} pixels differ, the first at ${first}`
}

/** `stream`: the program's descriptor 3 as a two-way stream of Node. */
export class NodeDesk extends Desk {
  constructor (stream, options = {}) {
    super(options)
    const { width = 1000, height = 700, scale = 100, frameMs = 16 } = options
    Object.assign(this, { stream, screen: { width, height, scale }, windows: new Map(), active: null, hovered: null, clipboard: null, cursor: 0, textInput: false, gone: false, counts: { pictures: 0, bytes: 0 } })
    const answered = new Map() // by window: when
    const reader = createReader({
      command: (c) => this.command(c),
      pixelBuffer: ({ w, h }) => new Uint8Array(w * h * 4),
      pixels: (info, rgba) => {
        this.pixels(info, rgba)
        // As a page answers: at once, but one a frame for each window.
        const now = performance.now(), due = Math.max(now, (answered.get(info.window) ?? 0) + frameMs)
        answered.set(info.window, due)
        const answer = () => this.send(presentedMessage(info.window))
        if (due <= now) answer()
        else setTimeout(answer, due - now)
      },
    })
    stream.on('data', (part) => reader.push(part))
    stream.on('end', () => { this.gone = true })
    stream.on('error', () => { this.gone = true })
    this.send(screenMessage(width, height, scale))
  }

  send (bytes) {
    if (!this.gone) this.stream.write(bytes)
  }

  /** Until Java has said that a field which takes text has the focus, or has it no longer. */
  async textField (wanted) {
    await this.until(() => this.textInput === wanted, `TEXT_INPUT ${wanted}`, 20)
  }

  resize (width, height, scale = this.screen.scale) {
    this.screen = { width, height, scale }
    this.send(screenMessage(width, height, scale))
  }

  command ({ op, window: id, a, b, c, d, text }) {
    if (op === OP.CREATE) return void this.windows.set(id, { id, kind: a, owner: b, title: '', visible: false, state: 0, x: 0, y: 0, width: 1, height: 1, active: false, blocked: false, painted: false, pixels: null })
    if (op === OP.DISPOSE) return void this.windows.delete(id)
    if (op === OP.CLIPBOARD) this.clipboard = text
    else if (op === OP.CURSOR) this.cursor = a
    else if (op === OP.TEXT_INPUT) this.textInput = a !== 0
    else if (op === OP.BEEP) this.beeps = (this.beeps ?? 0) + 1
    const win = this.windows.get(id)
    if (!win) return
    if (op === OP.BOUNDS) Object.assign(win, { x: a, y: b, width: c, height: d })
    else if (op === OP.SHOW) win.visible = a !== 0
    else if (op === OP.TITLE) win.title = text ?? ''
    else if (op === OP.STATE) win.state = a
    else if (op === OP.BLOCKED) win.blocked = a !== 0
    else if (op === OP.ACTIVE) {
      win.active = a !== 0
      if (win.active) this.active = win
      else if (this.active === win) this.active = null
    }
  }

  pixels ({ window: id, width, height, x, y, w, h }, rgba) {
    const win = this.windows.get(id)
    this.counts.pictures++
    this.counts.bytes += rgba.length
    this.lastPixels = Date.now()
    if (!win) return
    if (!win.pixels || win.pixels.width !== width || win.pixels.height !== height) win.pixels = { width, height, rgba: new Uint8Array(width * height * 4) }
    for (let row = 0; row < h; row++) win.pixels.rgba.set(rgba.subarray(row * w * 4, (row + 1) * w * 4), ((y + row) * width + x) * 4)
    win.painted = true
  }

  async list () {
    return [...this.windows.values()].map(({ pixels, ...rest }) => rest)
  }

  async shot ({ id }) {
    const { width, height, rgba } = this.windows.get(id).pixels
    return { width, height, rgba: rgba.slice() }
  }

  mouse (win, id, button, x, y, modifiers, clicks = 0) {
    this.send(eventMessage([KIND.MOUSE, win.id, id, button, x, y, modifiers, clicks, id === PRESSED && button === 3 ? 1 : 0]))
  }

  async move (win, x, y) {
    if (this.hovered !== win.id) {
      if (this.hovered !== null && this.windows.has(this.hovered)) this.mouse({ id: this.hovered }, EXITED, 0, 0, 0, 0)
      this.mouse(win, ENTERED, 0, x, y, 0)
      this.hovered = win.id
    }
    this.mouse(win, MOVED, 0, x, y, 0)
  }

  async press (win, x, y, button, clicks) {
    await this.move(win, x, y)
    this.mouse(win, PRESSED, button, x, y, BUTTON_MASK[button], clicks)
    this.mouse(win, RELEASED, button, x, y, 0, clicks)
  }

  async drag (win, from, to, steps = 5) {
    await this.move(win, ...from)
    this.mouse(win, PRESSED, 1, ...from, MOD.BUTTON1, 1)
    for (let i = 1; i <= steps; i++) this.mouse(win, DRAGGED, 1, ...from.map((v, axis) => Math.round(v + (to[axis] - v) * i / steps)), MOD.BUTTON1)
    this.mouse(win, RELEASED, 1, ...to, 0, 1)
  }

  async wheel (win, x, y, notches) {
    await this.move(win, x, y)
    this.send(eventMessage([KIND.WHEEL, win.id, x, y, 0, notches * 100]))
  }

  /** `name`: a KeyboardEvent's key; `held`: 'Control', 'Shift' or 'Alt'. */
  async key (name, held = null) {
    const event = { key: name, code: codeOf(name), location: 0, shiftKey: held === 'Shift' || /^[A-Z]$/.test(name), ctrlKey: held === 'Control', altKey: held === 'Alt', metaKey: false }
    const modifiers = keyModifiers(event), code = keyCode(event), char = keyChar(event, code, modifiers)
    const win = await this.until(() => this.active, 'an active window')
    this.send(eventMessage([KIND.KEY, win.id, 401, code, char, modifiers, LOCATION.STANDARD]))
    const text = typedText(event, char, modifiers)
    if (text) this.send(eventMessage([KIND.TYPED, win.id], text))
    this.send(eventMessage([KIND.KEY, win.id, 402, code, char, modifiers, LOCATION.STANDARD]))
  }

  async paste (text) {
    this.send(eventMessage([KIND.PASTE, 0], text))
    await this.key('v', 'Control')
  }

  async close (win) {
    this.send(eventMessage([KIND.CLOSE, win.id]))
  }

  async setState (win, state) {
    this.send(eventMessage([KIND.SET_STATE, win.id, state]))
  }

  async reshape (win, x, y, width, height) {
    Object.assign(this.windows.get(win.id), { x, y, width, height })
    this.send(eventMessage([KIND.RESHAPE, win.id, x, y, width, height]))
  }
}

/** The same user in Chromium, at the page plugin/tests/windows/harness.html. `browser`: what its open() gave. */
export class ChromeDesk extends Desk {
  constructor (page, options = {}) {
    super(options)
    Object.assign(this, { page, gone: false })
  }

  static async beside (browser, stream, options = {}) {
    const { page } = browser
    const desk = new ChromeDesk(page, options)
    await page.exposeFunction('toJava', (b64) => void stream.write(Buffer.from(b64, 'base64')))
    await browser.goto()
    await page.waitForFunction(() => window.T)
    await page.evaluate(({ width = 1000, height = 700 }) => {
      Object.assign(document.getElementById('screen').style, { left: '0px', top: '0px', width: `${width}px`, height: `${height}px` })
      T.bridge()
    }, options)
    stream.on('data', (data) => {
      desk.lastPixels = Date.now()
      page.evaluate((b64) => T.fromJava(b64), data.toString('base64')).catch(() => {})
    })
    stream.on('end', () => { desk.gone = true })
    return desk
  }

  list () {
    return this.page.evaluate(() => [...document.querySelectorAll('.orv-window')].map((node) => ({
      id: Number(node.dataset.window), kind: node.classList.contains('orv-framed') ? 1 : 0, title: node.querySelector('.orv-name')?.textContent ?? '',
      visible: !node.hidden, active: node.classList.contains('orv-active'), painted: !node.classList.contains('orv-blank'),
      x: node.offsetLeft, y: node.offsetTop, width: node.offsetWidth, height: node.offsetHeight
    })))
  }

  /** The page is asked how its canvases change where nothing else tells of pixels. */
  async watchPixels () {
    await this.page.evaluate(() => {
      const put = CanvasRenderingContext2D.prototype.putImageData
      window.orvPictures = { count: 0, last: 0, bytes: 0 }
      CanvasRenderingContext2D.prototype.putImageData = function (image, ...rest) {
        Object.assign(window.orvPictures, { count: window.orvPictures.count + 1, last: Date.now(), bytes: window.orvPictures.bytes + image.data.length })
        return put.call(this, image, ...rest)
      }
    })
    const look = async () => {
      const seen = await this.page.evaluate(() => window.orvPictures).catch(() => null)
      if (seen === null) return
      this.lastPixels = seen.last
      this.counts = { pictures: seen.count, bytes: seen.bytes }
      setTimeout(look, 100).unref()
    }
    await look()
  }

  async shot ({ id }) {
    const { width, height, b64 } = await this.page.evaluate((window) => {
      const canvas = document.querySelector(`[data-window="${window}"] canvas`)
      const { data } = canvas.getContext('2d').getImageData(0, 0, canvas.width, canvas.height)
      let text = ''
      for (let i = 0; i < data.length; i += 32768) text += String.fromCharCode(...data.subarray(i, i + 32768))
      return { width: canvas.width, height: canvas.height, b64: btoa(text) }
    }, id)
    return { width, height, rgba: new Uint8Array(Buffer.from(b64, 'base64')) }
  }

  async at ({ id }, x, y) {
    const box = await this.page.locator(`[data-window="${id}"]`).boundingBox()
    return [box.x + x + 0.5, box.y + y + 0.5]
  }

  async move (win, x, y) {
    await this.page.mouse.move(...await this.at(win, x, y))
  }

  async press (win, x, y, button, clicks) {
    await this.move(win, x, y)
    const which = { button: ['', 'left', 'middle', 'right'][button], clickCount: clicks }
    await this.page.mouse.down(which)
    await this.page.mouse.up(which)
  }

  async drag (win, from, to, steps = 5) {
    await this.move(win, ...from)
    await this.page.mouse.down()
    await this.page.mouse.move(...await this.at(win, ...to), { steps })
    await this.page.mouse.up()
  }

  async wheel (win, x, y, notches) {
    await this.move(win, x, y)
    for (let i = 0; i < Math.abs(notches); i++) await this.page.mouse.wheel(0, Math.sign(notches) * 100)
  }

  async key (name, held = null) {
    await this.until(async () => (await this.list()).some((w) => w.active), 'an active window')
    await this.page.keyboard.press(held ? `${held}+${name}` : name)
  }

  async paste (text) {
    await this.page.evaluate((t) => navigator.clipboard.writeText(t), text)
    await this.key('KeyV', 'Control')
  }

  async close ({ id }) {
    await this.page.locator(`[data-window="${id}"]`).getByRole('button', { name: 'Close' }).click()
  }
}
