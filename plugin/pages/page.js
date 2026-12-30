// The page of a project that is a jar and its settings: a terminal, the program's windows, or the page the program serves,
// as "show" says. The data of the site is read from site.json, which the build wrote beside Java.
//
// Node's modules and the Java starter are loaded only once the page knows it is in Orivon: in another browser the modules
// that stand for Node's cannot even be set up, and the page would stay at "Starting Java...".
import { frameAddress, webPage } from './web-address.js'

const SITE = '/orivon-plugins/orivon-jvm-wasm/site.json'
/** How much of the output the page keeps, and how many of its last lines an error repeats. */
const KEPT = 200_000
const LAST = 15
/** Of one line of those. */
const KEPT_LINE = 2000
/** How long a piece of the output grows before the next begins: the oldest pieces are what goes. */
const PIECE = 4096
const RETRY_MS = 500
let scrolling = 0

const element = (id) => document.getElementById(id)
const output = element('output')
const status = element('status')
let last = []
let kept = 0
/** Asked before anything is added, once a frame: after it, or after the page's own scroll, the end is no longer where the reader is. */
const atEnd = () => output.scrollHeight - output.scrollTop - output.clientHeight < 40

/** A terminal's colour, cursor and title codes mean nothing here. */
const plain = (text) => text.replace(/\x1b(?:\[[0-9;?]*[A-Za-z]|\][^\x07\x1b]*(?:\x07|\x1b\\))/g, '')

/** A program may write a letter at a time: it joins the piece before it, and nothing here looks through all that is kept. */
function say (text, error = false) {
  const name = error ? 'error' : ''
  if (!scrolling && atEnd()) scrolling = requestAnimationFrame(() => { scrolling = 0; output.scrollTop = output.scrollHeight })
  let span = output.lastChild
  if (span === null || span.className !== name || span.textContent.length > PIECE) {
    span = document.createElement('span')
    span.className = name
    span.append('')
    output.append(span)
  }
  const said = plain(text)
  span.firstChild.appendData(said)
  kept += said.length
  while (kept > KEPT && output.firstChild !== span) {
    kept -= output.firstChild.textContent.length
    output.firstChild.remove()
  }
}

/** The last lines, of which the newest may still be on its way. */
function remember (text) {
  const lines = `${last.pop() ?? ''}${plain(text)}`.split('\n')
  const end = lines.pop().slice(-KEPT_LINE)
  last = [...last, ...lines.filter((line) => line.trim() !== '').map((line) => line.slice(0, KEPT_LINE))].slice(-LAST)
  last.push(end)
}

function fail (text) {
  const lines = last.filter((line) => line.trim() !== '').slice(-LAST)
  status.textContent = lines.length === 0 ? text : `${text}\n${lines.join('\n')}`
  status.className = 'failed'
  document.body.classList.add('ended')
  element('line').disabled = true
}

/**
 * The program's own page in a frame of the app's. The browser loads it only while the site itself listens on that port, so it is
 * asked for again until the program serves. The frame starts empty: a load can be waited for only once the frame is there.
 */
function frame (address) {
  const view = document.createElement('webview')
  const shown = frameAddress(address)
  let stopped = false
  let again
  const load = async () => {
    try {
      await view.loadURL(shown)
      if (!stopped) status.textContent = `The program serves on port ${String(address.port)}.`
    } catch {
      if (stopped) return
      status.textContent = `Waiting for the program to serve on port ${String(address.port)}...`
      again = setTimeout(load, RETRY_MS)
    }
  }
  view.addEventListener('did-finish-load', () => { void load() }, { once: true })
  view.setAttribute('src', 'about:blank')
  element('show').append(view)
  return () => { stopped = true; clearTimeout(again) }
}

/** Whether this is the only tab of the site that runs the program. A tab loaded again waits a moment for what it held before. */
async function onlyOne () {
  return await new Promise((resolve, reject) => {
    navigator.locks.request('orivon-jvm-wasm single', { signal: AbortSignal.timeout(3000) }, async () => { resolve(true); await new Promise(() => {}) })
      .catch((error) => { if (error.name === 'TimeoutError' || error.name === 'AbortError') resolve(false); else reject(error) })
  })
}

const NO_ORIVON = 'Java was not started: it needs Orivon. This browser gives a site no sockets and no files.'

async function start () {
  if (globalThis.orivon === undefined) throw new Error(NO_ORIVON)
  const [{ spawn }, { promises }, { createJava, notAllowed }, { showWindows }] = await Promise.all([
    import('child_process'), import('fs'), import('../runtime/java.js'), import('../runtime/windows.js')
  ])
  const answer = await fetch(SITE)
  if (!answer.ok) throw new Error(`the site has no ${SITE}: it was not built by orivon-sdk with orivon-jvm-wasm`)
  const data = await answer.json()
  if (data.jar === undefined) throw new Error('package.json names no jar to run: "orivon-jvm": { "jar": "app.jar" }')
  document.title = data.jar.split('/').pop().replace(/\.jar$/, '')
  const address = data.show === undefined ? undefined : webPage(data.show)
  if (data.show === 'window') document.body.classList.add('shows', 'windows')
  else if (address !== undefined) document.body.classList.add('shows')

  const refused = await notAllowed()
  if (refused !== undefined) { fail(refused); return }

  if (data.single === true && !await onlyOne()) throw new Error('This program already runs in another tab of this site. Close that tab, then load this page again.')
  const java = createJava(data, spawn, showWindows, promises)
  const child = java(['-jar', data.jar, ...data.args], data.show === 'window' ? { windows: element('show') } : {})
  const decoders = { stdout: new TextDecoder(), stderr: new TextDecoder() }
  for (const name of ['stdout', 'stderr']) {
    child[name].on('data', (chunk) => {
      const text = decoders[name].decode(chunk, { stream: true })
      remember(text)
      say(text, name === 'stderr')
    })
  }
  if (data.show !== 'window') child.stdio[3]?.on('data', () => {})
  element('input').addEventListener('submit', (event) => {
    event.preventDefault()
    const line = element('line')
    say(`${line.value}\n`)
    // Whoever sends a line wants the answer, wherever they had scrolled to.
    output.scrollTop = output.scrollHeight
    child.stdin.write(`${line.value}\n`)
    line.value = ''
  })
  // Ctrl+D on an empty line is the end of input, as in a terminal: a program that reads all of it goes on then.
  element('line').addEventListener('keydown', (event) => {
    const line = element('line')
    if (!(event.ctrlKey && event.key === 'd') || line.value !== '') return
    event.preventDefault()
    child.stdin.end()
    line.disabled = true
    line.placeholder = 'Input has ended'
  })
  let stop = () => {}
  let started = true
  child.on('spawn', () => {
    status.textContent = 'Java is running.'
    if (address !== undefined) stop = frame(address)
  })
  child.on('error', (error) => { started = false; fail(`Java could not be started: ${error.message.replace(/^spawn \S+ [A-Z]+: /, '')}`) })
  child.on('close', (code, signal) => {
    stop()
    if (!started) return
    if (code === 0) { status.textContent = 'Java ended.'; document.body.classList.add('ended') } else fail(signal === null ? `Java ended with code ${String(code)}.` : `Java was ended by ${signal}.`)
  })
}

start().catch((error) => { fail(error.message) })
