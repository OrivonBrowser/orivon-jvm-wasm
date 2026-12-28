// A start that waits for an answer, held to what Node's own child does: here the child is a program of this computer.
import assert from 'node:assert/strict'
import { spawn } from 'node:child_process'
import { once } from 'node:events'
import { test } from 'node:test'
import { LaterChild } from '../runtime/start-later.js'

const node = (script, stdio = ['pipe', 'pipe', 'pipe', 'pipe']) => [process.execPath, ['-e', script], { stdio }]
/** `LaterChild` of `asked`, started when `go()` is called; `events` is what it told, in order. */
function later (asked) {
  let go, refuse
  const child = new LaterChild(new Promise((resolve, reject) => { go = () => resolve(() => spawn(...asked)); refuse = reject }), asked)
  const events = []
  for (const name of ['spawn', 'error', 'exit', 'close']) child.on(name, (...args) => events.push([name, ...args.map((one) => (one instanceof Error ? one.message : one))]))
  return { child, events, go, refuse }
}
const all = async (stream) => { let text = ''; for await (const part of stream) text += part; return text }

test('what is written before the child is there reaches it, and its streams, end and pid are the child\'s', async () => {
  const { child, events, go } = later(node(`process.stdin.on('data', (d) => process.stdout.write('got ' + d)).on('end', () => { process.stderr.write('no more'); process.exitCode = 3 })`))
  child.stdin.write('one ')
  child.stdin.end('two')
  assert.equal(child.pid, undefined)
  setTimeout(go, 20)
  const said = Promise.all([all(child.stdout), all(child.stderr)])
  await once(child, 'close')
  assert.deepEqual((await said).map((text) => text.replaceAll('got ', '')), ['one two', 'no more'])
  assert.equal(typeof child.pid, 'number')
  assert.deepEqual(events, [['spawn'], ['exit', 3, null], ['close', 3, null]])
  assert.equal(child.exitCode, 3)
})

test('descriptor 3 goes both ways', async () => {
  const { child, go } = later(node(`const s = new (require('net').Socket)({ fd: 3 }); s.on('data', (d) => { s.end('back ' + d) })`))
  child.stdio[3].write('there')
  go()
  const [data] = await once(child.stdio[3], 'data')
  assert.equal(String(data), 'back there')
  child.stdio[3].end()
  assert.deepEqual(await once(child, 'close'), [0, null])
})

test('a lot of output arrives whole at a slow reader, and output nobody reads does not hold the end back', async () => {
  const size = 3_000_000
  const one = later(node(`process.stdout.write('x'.repeat(${String(size)}))`))
  one.go()
  let got = 0
  for await (const part of one.child.stdout) { got += part.length; await new Promise((resolve) => setTimeout(resolve, 1)) }
  assert.equal(got, size)
  const other = later(node(`process.stdout.write('x'.repeat(1000))`))
  other.go()
  assert.deepEqual(await once(other.child, 'close'), [0, null])
})

test('a kill before the start: no child is made, and the end is told as a child\'s', async () => {
  const { child, events, go } = later([process.execPath, ['-e', 'throw new Error("started")'], { stdio: ['pipe', 'pipe', 'inherit'] }])
  assert.equal(child.kill(0), true)
  assert.equal(child.kill(), true)
  assert.equal(child.killed, true)
  go()
  assert.equal(await all(child.stdout), '')
  if (events.length < 3) await once(child, 'close')
  await new Promise((resolve) => setTimeout(resolve, 100))
  assert.deepEqual(events, [['spawn'], ['exit', null, 'SIGTERM'], ['close', null, 'SIGTERM']])
  assert.equal(child.kill(), false)
  assert.equal(child.pid, undefined)
})

test('a kill after the start reaches the child', async () => {
  const { child, go } = later(node('setInterval(() => {}, 1000)'))
  go()
  await once(child, 'spawn')
  assert.equal(child.kill('SIGKILL'), true)
  assert.deepEqual(await once(child, 'close'), [null, 'SIGKILL'])
})

test('files that do not come are an error of the start, with Node\'s code', async () => {
  const { child, events, refuse } = later(node(''))
  refuse(new Error('the site answered 404'))
  child.stdin.write('nobody')
  const [error] = await once(child, 'error')
  assert.equal(error.code, 'ENOENT')
  assert.deepEqual(events, [['error', `spawn ${process.execPath} ENOENT: the site answered 404`], ['close', -2, null]])
})

