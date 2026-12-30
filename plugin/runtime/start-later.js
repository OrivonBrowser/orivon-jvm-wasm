// A start of Java whose outcome only an answer of the browser tells (a page that was refused): `spawn` answers at once, and
// this stands for the child. What is written to it is kept, a kill is remembered, and `pid` is undefined until the child is
// made, as for a start that fails.
import { EventEmitter } from 'events'
import { Duplex } from 'stream'

/** One stream of the child, before the child is there: it takes over `link`'s stream when it is. */
class Pipe extends Duplex {
  #to
  #waiting = []

  constructor (readable, writable) {
    super({ readable, writable, emitClose: true, autoDestroy: true, allowHalfOpen: true })
  }

  link (stream) {
    this.#to = stream
    if (this.destroyed) { stream.destroy(); return }
    if (this.readable) {
      stream.on('data', (data) => { if (!this.push(data)) stream.pause() })
      stream.on('end', () => { this.push(null) })
    }
    stream.on('error', (error) => { this.destroy(error) })
    for (const work of this.#waiting.splice(0)) work(stream)
  }

  /** The child never came: a reader finds the end, a writer that nobody reads. */
  over () {
    this.on('error', () => {})
    if (this.readable) { this.push(null); this.resume() } else this.destroy()
    this.#waiting = []
  }

  #with (work) { if (this.#to === undefined) this.#waiting.push(work); else work(this.#to) }

  _read () { this.#to?.resume() }
  _write (chunk, encoding, done) { this.#with((stream) => { stream.write(chunk, encoding, done) }) }
  _final (done) { this.#with((stream) => { stream.end(() => { done() }) }) }
  _destroy (error, done) { this.#to?.destroy(); done(error) }
}

const isPipe = (mode) => mode === 'pipe' || mode === 'overlapped'

export class LaterChild extends EventEmitter {
  pid = undefined
  exitCode = null
  signalCode = null
  killed = false
  connected = false
  #child
  #over = false
  #held = true

  /** `ready` answers the function that makes the child, once it can be made. `[command, args, options]` are what `spawn` was asked. */
  constructor (ready, [command, args, options], orivonCode = 'denied') {
    super()
    this.spawnfile = command
    this.spawnargs = [options.argv0 ?? command, ...args]
    this.stdio = options.stdio.map((mode, fd) => (isPipe(mode) ? new Pipe(fd > 0, fd === 0 || fd > 2) : null))
    ;[this.stdin, this.stdout, this.stderr] = this.stdio
    ready.then((make) => {
      if (this.#over) return
      this.#take(make())
    }).catch((error) => { this.#fail(command, error, orivonCode) })
  }

  #take (child) {
    this.#child = child
    this.pid = child.pid
    if (!this.#held) child.unref()
    for (const [fd, pipe] of this.stdio.entries()) if (pipe !== null) pipe.link(child.stdio[fd])
    child.on('spawn', () => { this.emit('spawn') })
    child.on('error', (error) => { this.exitCode = child.exitCode; this.emit('error', error) })
    child.on('exit', (code, signal) => {
      this.exitCode = code
      this.signalCode = signal
      // As Node does at the end of a child: what nobody reads holds nothing back.
      for (const pipe of this.#outputs()) if (pipe.readableFlowing === null && pipe.listenerCount('readable') === 0) pipe.resume()
      this.emit('exit', code, signal)
    })
    child.on('close', (code, signal) => { this.#closed(code, signal) })
  }

  #outputs () { return this.stdio.slice(1).filter((pipe) => pipe !== null) }

  /** 'close' comes after the last of the output, which may still be on its way through the streams here. */
  #closed (code, signal) {
    this.#over = true
    const open = this.#outputs().filter((pipe) => !pipe.destroyed && !pipe.readableEnded)
    let left = open.length
    const one = () => { left -= 1; if (left === 0) this.emit('close', code, signal) }
    if (left === 0) this.emit('close', code, signal)
    // A two-way stream stays open for writing: its end is enough.
    for (const pipe of open) { let told = false; for (const name of ['end', 'close']) pipe.once(name, () => { if (!told) { told = true; one() } }) }
  }

  #fail (command, cause, orivonCode) {
    if (this.#over || this.#child !== undefined) return
    this.#over = true
    this.exitCode = -2
    for (const pipe of this.stdio) pipe?.over()
    this.emit('error', Object.assign(new Error(`spawn ${command} ENOENT: ${cause.message}`), { errno: -2, code: 'ENOENT', syscall: `spawn ${command}`, path: command, spawnargs: this.spawnargs.slice(1), ...(orivonCode === null ? {} : { orivonCode }) }))
    this.emit('close', -2, null)
  }

  kill (signal) {
    if (this.#child !== undefined) {
      const sent = this.#child.kill(signal)
      this.killed = this.#child.killed
      return sent
    }
    if (this.#over) return false
    if (signal === 0) return true
    this.#over = true
    this.killed = true
    this.signalCode = typeof signal === 'string' ? signal : 'SIGTERM'
    for (const pipe of this.stdio) pipe?.over()
    setTimeout(() => { this.emit('spawn'); this.emit('exit', null, this.signalCode); this.emit('close', null, this.signalCode) }, 0)
    return true
  }

  ref () { this.#held = true; this.#child?.ref() }
  unref () { this.#held = false; this.#child?.unref() }
  resize (columns, rows) { this.#child?.resize?.(columns, rows) }
  [Symbol.dispose ?? Symbol.for('nodejs.dispose')] () { this.kill() }
}
