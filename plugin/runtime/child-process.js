// The app's `child_process`: the shim's own, but for a command that is Java, which starts in the page as `java()` does.
import { javaLine } from './command-line.js'
import { layHome } from './home.js'
import { createJava, isJava } from './java.js'

const PROMISIFY = Symbol.for('nodejs.util.promisify.custom')
/** Node's own. */
const MAX_BUFFER = 1024 * 1024

const cannot = (what, why) => Object.assign(new Error(`orivon-jvm-wasm: ${what}: ${why}`), { code: 'ERR_ORIVON_NOT_APPLICABLE' })

/** `(args?, options?, callback?)` as `spawn` and `execFile` take them. */
function parts (rest) {
  const callback = typeof rest[rest.length - 1] === 'function' ? rest.pop() : undefined
  const args = Array.isArray(rest[0]) ? rest.shift() : (rest[0] === undefined || rest[0] === null ? (rest.shift(), []) : [])
  return { args, options: rest[0] ?? {}, callback }
}

/** The output of `child`, handed to `callback` as `execFile` hands it; `merge` puts stderr after stdout, as `2>&1` asks. */
function collect (child, options, command, merge, callback) {
  const encoding = options.encoding === undefined ? 'utf8' : options.encoding
  const chunks = { stdout: [], stderr: [] }
  const sizes = { stdout: 0, stderr: 0 }
  const limit = options.maxBuffer ?? MAX_BUFFER
  let failure
  let done = false
  const joined = (list) => {
    const all = globalThis.Buffer === undefined ? undefined : globalThis.Buffer.concat(list)
    const bytes = all ?? list.reduce((held, one) => { const next = new Uint8Array(held.length + one.length); next.set(held); next.set(one, held.length); return next }, new Uint8Array(0))
    return encoding === null || encoding === 'buffer' ? bytes : (all === undefined ? new TextDecoder().decode(bytes) : all.toString(encoding))
  }
  for (const name of ['stdout', 'stderr']) {
    child[name]?.on('data', (data) => {
      const to = merge ? 'stdout' : name
      if (failure !== undefined) return
      sizes[to] += data.length
      if (sizes[to] > limit) {
        failure = Object.assign(new RangeError(`${to} maxBuffer length exceeded`), { code: 'ERR_CHILD_PROCESS_STDIO_MAXBUFFER' })
        child.kill(options.killSignal ?? 'SIGTERM')
        return
      }
      chunks[to].push(data)
    })
  }
  const finish = (error) => {
    if (done) return
    done = true
    const stdout = joined(chunks.stdout)
    const stderr = joined(chunks.stderr)
    callback?.(error === null ? null : Object.assign(error, { stdout, stderr, cmd: command }), stdout, stderr)
  }
  child.on('error', (error) => { finish(error) })
  child.once('close', (code, signal) => {
    if (failure !== undefined) finish(failure)
    else if (code === 0 && signal === null) finish(null)
    else finish(Object.assign(new Error(`Command failed: ${command}\n${String(joined(chunks.stderr))}`), { code, signal, killed: child.killed }))
  })
}

const promised = (run) => (...args) => {
  let child
  const promise = new Promise((resolve, reject) => {
    child = run(...args, (error, stdout, stderr) => { if (error === null) resolve({ stdout, stderr }); else reject(error) })
  })
  return Object.assign(promise, { child })
}

/** `real` with the starts of Java answered in the page. */
export function wrapChildProcess (real, data, show, fs, isFolder, files) {
  const java = createJava(data, real.spawn, show, fs, isFolder)
  const env = () => ({ ...(globalThis.process?.env ?? {}), JAVA_HOME: data?.home })
  // What an app reads before it starts Java: where it is, and `java` on the PATH.
  const page = globalThis.process?.env
  if (data !== null && data !== undefined && page !== undefined && page.JAVA_HOME === undefined) {
    page.JAVA_HOME = files === undefined ? data.home : layHome(data, files)
    if (files !== undefined) page.PATH = `${page.PATH ?? '/usr/local/bin:/usr/bin:/bin'}:${page.JAVA_HOME}/bin`
  }

  /** The start a command and its arguments make, `shell` as `spawn` takes it: the line is read as `exec` reads one. */
  const asked = (command, args, options) => {
    if (options.shell === undefined || options.shell === false || options.shell === '') return isJava(command) ? { command, args, env: {} } : undefined
    return javaLine([command, ...args].join(' '), options.env ?? env())
  }
  const started = (found, options) => {
    const cwd = found.cwd === undefined ? options.cwd : (found.cwd.startsWith('/') || options.cwd === undefined ? found.cwd : `${options.cwd}/${found.cwd}`)
    const own = Object.keys(found.env).length === 0 ? options.env : { ...(options.env ?? globalThis.process?.env), ...found.env }
    const { shell, ...rest } = options
    return java(found.args, { ...rest, ...(cwd === undefined ? {} : { cwd }), ...(own === undefined ? {} : { env: own }) })
  }

  function spawn (command, ...rest) {
    const { args, options } = parts([...rest])
    const found = asked(command, args, options)
    if (found === undefined) return real.spawn(command, ...rest)
    if (found.refused !== undefined) throw cannot(`spawn ${command}`, `Java is started with no shell, so "${found.refused}" cannot be used around it`)
    return started(found, options)
  }

  function execFile (file, ...rest) {
    const { args, options, callback } = parts([...rest])
    const found = asked(file, args, options)
    if (found === undefined) return real.execFile(file, ...rest)
    if (found.refused !== undefined) throw cannot(`execFile ${file}`, `Java is started with no shell, so "${found.refused}" cannot be used around it`)
    const child = started(found, { ...options, stdio: 'pipe' })
    collect(child, options, [file, ...args].join(' '), found.merge === true, callback)
    return child
  }

  function exec (command, ...rest) {
    const callback = typeof rest[rest.length - 1] === 'function' ? rest.pop() : undefined
    const options = rest[0] ?? {}
    const found = typeof command === 'string' ? javaLine(command, options.env ?? env()) : undefined
    if (found === undefined) return real.exec(command, options, callback)
    if (found.refused !== undefined) {
      const error = cannot(`exec ${command}`, `Java is started with no shell, so "${found.refused}" cannot be used around it`)
      // As Node reports a command that cannot run: to the callback, never thrown.
      queueMicrotask(() => { callback?.(Object.assign(error, { cmd: command }), '', '') })
      return undefined
    }
    const { shell, ...plain } = options
    const child = started(found, { ...plain, stdio: 'pipe' })
    collect(child, options, command, found.merge, callback)
    return child
  }

  const sync = (name, run) => (command, ...rest) => {
    const line = name === 'execSync' ? javaLine(String(command), env()) !== undefined : isJava(command)
    if (line) throw cannot(`${name} ${command}`, 'Java runs beside the page, which cannot wait for it; use spawn, execFile or exec')
    return run(command, ...rest)
  }

  execFile[PROMISIFY] = promised(execFile)
  exec[PROMISIFY] = promised(exec)
  return {
    ...real,
    spawn,
    execFile,
    exec,
    spawnSync: sync('spawnSync', real.spawnSync),
    execSync: sync('execSync', real.execSync),
    execFileSync: sync('execFileSync', real.execFileSync)
  }
}
