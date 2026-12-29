// SPDX-License-Identifier: MIT
// What a KeyboardEvent is in Java: the key code says which key, the character what the browser says it types.

/** java.awt.event.KeyEvent's VK_ constants that a page can produce; a test holds them to desktop Java's. */
export const VK = Object.freeze({
  UNDEFINED: 0, CANCEL: 3, BACK_SPACE: 8, TAB: 9, ENTER: 10, CLEAR: 12, SHIFT: 16, CONTROL: 17, ALT: 18, PAUSE: 19,
  CAPS_LOCK: 20, KANA: 21, KANJI: 25, ESCAPE: 27, CONVERT: 28, NONCONVERT: 29, SPACE: 32, PAGE_UP: 33, PAGE_DOWN: 34,
  END: 35, HOME: 36, LEFT: 37, UP: 38, RIGHT: 39, DOWN: 40, COMMA: 44, MINUS: 45, PERIOD: 46, SLASH: 47, SEMICOLON: 59,
  EQUALS: 61, OPEN_BRACKET: 91, BACK_SLASH: 92, CLOSE_BRACKET: 93, NUMPAD0: 96, MULTIPLY: 106, ADD: 107, SEPARATOR: 108,
  SUBTRACT: 109, DECIMAL: 110, DIVIDE: 111, F1: 112, F13: 61440, DELETE: 127, NUM_LOCK: 144, SCROLL_LOCK: 145,
  AMPERSAND: 150, ASTERISK: 151, QUOTEDBL: 152, LESS: 153, PRINTSCREEN: 154, INSERT: 155, HELP: 156, GREATER: 160,
  BRACELEFT: 161, BRACERIGHT: 162, BACK_QUOTE: 192, QUOTE: 222, AT: 512, COLON: 513, CIRCUMFLEX: 514, DOLLAR: 515,
  EURO_SIGN: 516, EXCLAMATION_MARK: 517, LEFT_PARENTHESIS: 519, NUMBER_SIGN: 520, PLUS: 521, RIGHT_PARENTHESIS: 522,
  UNDERSCORE: 523, WINDOWS: 524, CONTEXT_MENU: 525, ALT_GRAPH: 65406,
});

/** java.awt.event.InputEvent's *_DOWN_MASK. */
export const MOD = Object.freeze({
  SHIFT: 64, CTRL: 128, META: 256, ALT: 512, BUTTON1: 1024, BUTTON2: 2048, BUTTON3: 4096, ALT_GRAPH: 8192,
  BUTTON4: 16384, BUTTON5: 32768,
});
export const LOCATION = Object.freeze({ UNKNOWN: 0, STANDARD: 1, LEFT: 2, RIGHT: 3, NUMPAD: 4 });
export const CHAR_UNDEFINED = 0xffff;

const NAMED = {
  Enter: VK.ENTER, Backspace: VK.BACK_SPACE, Tab: VK.TAB, Escape: VK.ESCAPE, Delete: VK.DELETE, Insert: VK.INSERT,
  Home: VK.HOME, End: VK.END, PageUp: VK.PAGE_UP, PageDown: VK.PAGE_DOWN, ArrowLeft: VK.LEFT, ArrowUp: VK.UP,
  ArrowRight: VK.RIGHT, ArrowDown: VK.DOWN, Shift: VK.SHIFT, Control: VK.CONTROL, Alt: VK.ALT, AltGraph: VK.ALT_GRAPH,
  Meta: VK.WINDOWS, OS: VK.WINDOWS, ContextMenu: VK.CONTEXT_MENU, CapsLock: VK.CAPS_LOCK, NumLock: VK.NUM_LOCK,
  ScrollLock: VK.SCROLL_LOCK, Pause: VK.PAUSE, PrintScreen: VK.PRINTSCREEN, Help: VK.HELP, Cancel: VK.CANCEL,
  Clear: VK.CLEAR, Convert: VK.CONVERT, NonConvert: VK.NONCONVERT, KanaMode: VK.KANA, KanjiMode: VK.KANJI,
};

/** A printable character that has a key code of its own. */
const PRINTED = {
  ' ': VK.SPACE, ',': VK.COMMA, '-': VK.MINUS, '.': VK.PERIOD, '/': VK.SLASH, ';': VK.SEMICOLON, '=': VK.EQUALS,
  '[': VK.OPEN_BRACKET, '\\': VK.BACK_SLASH, ']': VK.CLOSE_BRACKET, '`': VK.BACK_QUOTE, "'": VK.QUOTE,
  '&': VK.AMPERSAND, '*': VK.ASTERISK, '"': VK.QUOTEDBL, '<': VK.LESS, '>': VK.GREATER, '{': VK.BRACELEFT,
  '}': VK.BRACERIGHT, '@': VK.AT, ':': VK.COLON, '^': VK.CIRCUMFLEX, $: VK.DOLLAR, '\u20ac': VK.EURO_SIGN,
  '!': VK.EXCLAMATION_MARK, '(': VK.LEFT_PARENTHESIS, '#': VK.NUMBER_SIGN, '+': VK.PLUS, ')': VK.RIGHT_PARENTHESIS,
  _: VK.UNDERSCORE,
};

/** By the key's place, for layouts that print nothing Java has a code for (Cyrillic, Greek, ...) and shifted keys. */
const PLACED = {
  Space: VK.SPACE, Comma: VK.COMMA, Minus: VK.MINUS, Period: VK.PERIOD, Slash: VK.SLASH, Semicolon: VK.SEMICOLON,
  Equal: VK.EQUALS, BracketLeft: VK.OPEN_BRACKET, Backslash: VK.BACK_SLASH, BracketRight: VK.CLOSE_BRACKET,
  Backquote: VK.BACK_QUOTE, Quote: VK.QUOTE, IntlBackslash: VK.LESS,
};
const NUMPAD = {
  NumpadMultiply: VK.MULTIPLY, NumpadAdd: VK.ADD, NumpadComma: VK.SEPARATOR, NumpadSubtract: VK.SUBTRACT,
  NumpadDecimal: VK.DECIMAL, NumpadDivide: VK.DIVIDE,
};

/** The key code of an event: letters by what the layout prints, as Java does, everything else by the key. */
export function keyCode(event) {
  const { key, code = '' } = event;
  if (key in NAMED) return NAMED[key];
  const f = /^F([1-9]|1[0-9]|2[0-4])$/.exec(key);
  if (f) return Number(f[1]) <= 12 ? VK.F1 + Number(f[1]) - 1 : VK.F13 + Number(f[1]) - 13;
  if (code.startsWith('Numpad')) {
    if (/^Numpad[0-9]$/.test(code) && /^[0-9]$/.test(key)) return VK.NUMPAD0 + Number(key);
    if (code in NUMPAD && key.length === 1) return NUMPAD[code];
  }
  if (/^[a-z]$/i.test(key)) return key.toUpperCase().charCodeAt(0);
  const letter = /^Key([A-Z])$/.exec(code);
  if (letter && !(key.length === 1 && key in PRINTED)) return letter[1].charCodeAt(0);
  const digit = /^Digit([0-9])$/.exec(code);
  if (digit) return 48 + Number(digit[1]);
  if (event.shiftKey && code in PLACED) return PLACED[code];
  if (key.length === 1 && key in PRINTED) return PRINTED[key];
  if (/^[0-9]$/.test(key)) return 48 + Number(key);
  return PLACED[code] ?? VK.UNDEFINED;
}

export function keyLocation(event) {
  return [LOCATION.STANDARD, LOCATION.LEFT, LOCATION.RIGHT, LOCATION.NUMPAD][event.location] ?? LOCATION.UNKNOWN;
}

/** Whether AltGr made this character: Windows reports it as Control with Alt. */
export function isAltGraph(event) {
  return event.getModifierState?.('AltGraph') === true && event.key.length === 1;
}

/** `commandIsControl`: on a Mac, Command with these letters is the Control that Java's shortcuts want. */
export function keyModifiers(event, commandIsControl = false) {
  const altGraph = isAltGraph(event) || event.key === 'AltGraph';
  let ctrl = event.ctrlKey && !altGraph, meta = event.metaKey;
  if (commandIsControl && meta && /^[acvxzys]$/i.test(event.key)) [ctrl, meta] = [true, false];
  return (event.shiftKey ? MOD.SHIFT : 0) | (ctrl ? MOD.CTRL : 0) | (meta ? MOD.META : 0)
    | (event.altKey && !altGraph ? MOD.ALT : 0) | (altGraph ? MOD.ALT_GRAPH : 0);
}

const CONTROL_CHARS = { [VK.ENTER]: 10, [VK.BACK_SPACE]: 8, [VK.TAB]: 9, [VK.ESCAPE]: 27, [VK.DELETE]: 127 };

/** The char of a KeyEvent, one UTF-16 unit, or CHAR_UNDEFINED. */
export function keyChar(event, code, modifiers) {
  if (code in CONTROL_CHARS) return CONTROL_CHARS[code];
  if (event.key.length !== 1) return CHAR_UNDEFINED;
  if (modifiers & MOD.CTRL && code >= 65 && code <= 90) return code - 64;
  return event.key.charCodeAt(0);
}

/** The text a press types besides the key event itself ('' if none). */
export function typedText(event, char, modifiers) {
  if (modifiers & MOD.META) return '';
  if (char !== CHAR_UNDEFINED) return String.fromCharCode(char);
  // Characters beyond one unit (an emoji key).
  return [...event.key].length === 1 ? event.key : '';
}
