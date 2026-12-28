// SPDX-License-Identifier: MIT
// The page's numbers are desktop Java's. DESKTOP_JAVA names the JDK.
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { CHAR_UNDEFINED, keyChar, keyCode, keyModifiers, LOCATION, MOD, typedText, VK } from '../../runtime/windows-keys.js';

const java = process.env.DESKTOP_JAVA;

test('the constants are those of desktop Java', { skip: !java && 'DESKTOP_JAVA is not set' }, () => {
  const out = execFileSync(`${java}/bin/java`, [fileURLToPath(new URL('java/Keys.java', import.meta.url))], {
    encoding: 'utf8', env: { ...process.env, JAVA_TOOL_OPTIONS: '', _JAVA_OPTIONS: '' },
  });
  const value = new Map(out.trim().split('\n').map((line) => line.split(' ')).map(([c, n, v]) => [`${c}.${n}`, Number(v)]));
  for (const [name, number] of Object.entries(VK)) assert.equal(number, value.get(`KeyEvent.VK_${name}`), `VK_${name}`);
  for (const [name, number] of Object.entries(MOD)) assert.equal(number, value.get(`InputEvent.${name === 'ALT_GRAPH' ? 'ALT_GRAPH' : name}_DOWN_MASK`), name);
  for (const [name, number] of Object.entries(LOCATION)) assert.equal(number, value.get(`KeyEvent.KEY_LOCATION_${name}`), name);
  assert.equal(CHAR_UNDEFINED, 65535);
});

const event = (key, code, extra = {}) => ({ key, code, location: 0, shiftKey: false, ctrlKey: false, altKey: false, metaKey: false, getModifierState: () => false, ...extra });
const code = (...args) => keyCode(event(...args));

test('the code says which key, whatever the layout prints', () => {
  assert.equal(code('a', 'KeyA'), 65);
  assert.equal(code('a', 'KeyQ'), 65); // AZERTY: what Java does on Linux
  assert.equal(code('\u0444', 'KeyA'), 65); // Cyrillic: the place
  assert.equal(code('&', 'Digit1'), 49); // AZERTY's digit row
  assert.equal(code('!', 'Digit1', { shiftKey: true }), 49);
  assert.equal(code('?', 'Slash', { shiftKey: true }), VK.SLASH);
  assert.equal(code(';', 'KeyZ'), VK.SEMICOLON); // Dvorak
  assert.equal(code(',', 'KeyM'), VK.COMMA);
  assert.equal(code('5', 'Numpad5'), 101);
  assert.equal(code('+', 'NumpadAdd'), VK.ADD);
  assert.equal(code('ArrowLeft', 'Numpad4'), VK.LEFT);
  assert.equal(code('F7', 'F7'), 118);
  assert.equal(code('F13', 'F13'), 61440);
  assert.equal(code('\u00e9', 'Digit2'), 50);
  assert.equal(code('\u00df', 'Minus'), VK.MINUS);
});

test('the character is what the browser says', () => {
  const char = (key, c, extra) => {
    const e = event(key, c, extra), m = keyModifiers(e);
    return [keyChar(e, keyCode(e), m), typedText(e, keyChar(e, keyCode(e), m), m)];
  };
  assert.deepEqual(char('\u00e9', 'Digit2'), [0xe9, '\u00e9']);
  assert.deepEqual(char('a', 'KeyA', { ctrlKey: true }), [1, '\u0001']);
  assert.deepEqual(char('Enter', 'Enter'), [10, '\n']);
  assert.deepEqual(char('ArrowLeft', 'ArrowLeft'), [65535, '']);
  assert.deepEqual(char('\ud83d\ude00', ''), [65535, '\ud83d\ude00']);
  assert.deepEqual(char('a', 'KeyA', { metaKey: true }), [97, '']);
});

test('AltGr is not Control and Alt, and Command is Control where asked', () => {
  const altgr = event('@', 'KeyQ', { ctrlKey: true, altKey: true, getModifierState: (n) => n === 'AltGraph' });
  assert.equal(keyModifiers(altgr), MOD.ALT_GRAPH);
  assert.equal(keyModifiers(event('c', 'KeyC', { metaKey: true }), true), MOD.CTRL);
  assert.equal(keyModifiers(event('c', 'KeyC', { metaKey: true })), MOD.META);
});
