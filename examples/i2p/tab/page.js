// `orivon` for a page of plain Chromium: `fs` and `net` asked of tab.mjs over one WebSocket, which has a folder and this
// computer's sockets. It stands in for the browser in what the router uses and grants everything: what a site may reach
// is the browser's to decide and is not shown here. `BRIDGE` is the address of the socket.
/* global BRIDGE, WebSocket */
const socket = new WebSocket(BRIDGE)
socket.binaryType = 'arraybuffer'
const open = new Promise((resolve) => { socket.onopen = resolve })
const waiting = new Map()
const text = [new TextEncoder(), new TextDecoder()]
let last = 0

socket.onmessage = ({ data }) => {
  const [head, bytes] = unpack(data)
  const { resolve, reject } = waiting.get(head.id)
  waiting.delete(head.id)
  if (head.error === undefined) resolve({ value: head.value, bytes })
  else reject(Object.assign(new Error(head.error.message), { name: 'OrivonError', code: head.error.code, platformCode: head.error.platformCode }))
}
socket.onclose = () => { for (const { reject } of waiting.values()) reject(new Error('the stand-in for the browser is gone')); waiting.clear() }

export function pack (head, bytes = new Uint8Array(0)) {
  const said = text[0].encode(JSON.stringify(head))
  const all = new Uint8Array(4 + said.length + bytes.length)
  new DataView(all.buffer).setUint32(0, said.length, true)
  all.set(said, 4)
  all.set(bytes, 4 + said.length)
  return all
}
export function unpack (buffer) {
  const length = new DataView(buffer).getUint32(0, true)
  return [JSON.parse(text[1].decode(new Uint8Array(buffer, 4, length))), new Uint8Array(buffer, 4 + length)]
}

async function ask (what, args = {}, bytes) {
  if (socket.readyState !== 1) await open
  const id = ++last
  return await new Promise((resolve, reject) => {
    waiting.set(id, { resolve, reject })
    // Copied in pack(): what the caller does with its memory after this call changes nothing.
    socket.send(pack({ id, what, ...args }, bytes))
  })
}
const value = async (what, args, bytes) => (await ask(what, args, bytes)).value

const fs = Object.fromEntries(['mkdir', 'readdir', 'stat', 'rm', 'rename', 'rmdir', 'utimes', 'chmod'].map((name) => [name, async (...args) => await value(`fs.${name}`, { args })]))
fs.readFile = async (path) => (await ask('fs.readFile', { args: [path] })).bytes
fs.writeFile = async (path, data) => { await ask('fs.writeFile', { args: [path] }, data) }
fs.open = async (path, flags) => {
  const file = await value('fs.open', { args: [path, flags] })
  return {
    id: `file-${file}`,
    closed: new Promise(() => {}),
    close: async () => { await ask('file.close', { file }) },
    read: async ({ position, length }) => (await ask('file.read', { file, position, length })).bytes,
    write: async ({ position, data }) => await value('file.write', { file, position }, data),
    stat: async () => await value('file.stat', { file }),
    truncate: async (length) => { await ask('file.truncate', { file, length }) },
    sync: async () => { await ask('file.sync', { file }) }
  }
}

function handle (made, more) {
  const { handle } = made
  let gone
  const closed = new Promise((resolve) => { gone = resolve })
  return { ...made, id: `net-${handle}`, closed, close: async () => { await ask('net.close', { handle }).catch(() => {}); gone() }, ...more }
}

const tcp = (made) => {
  const { handle: at } = made
  return handle(made, {
    readable: new ReadableStream({
      async pull (controller) {
        const { value, bytes } = await ask('tcp.read', { handle: at })
        if (value === 'end') controller.close(); else controller.enqueue(bytes)
      },
      cancel: async () => { await ask('net.close', { handle: at }).catch(() => {}) }
    }, { highWaterMark: 0 }),
    writable: new WritableStream({
      write: async (chunk) => { await ask('tcp.write', { handle: at }, chunk) },
      close: async () => { await ask('tcp.end', { handle: at }) },
      abort: async () => { await ask('tcp.reset', { handle: at }).catch(() => {}) }
    }),
    setNoDelay: async (on) => { await ask('tcp.noDelay', { handle: at, on }) },
    setKeepAlive: async (on, delay) => { await ask('tcp.keepAlive', { handle: at, on, delay }) },
    reset: async () => { await ask('tcp.reset', { handle: at }) }
  })
}

const server = (made) => handle(made, {
  connections: new ReadableStream({
    async pull (controller) {
      const { value } = await ask('server.accept', { handle: made.handle })
      if (value === 'end') controller.close(); else controller.enqueue(tcp(value))
    }
  }, { highWaterMark: 0 })
})

const udp = (made) => {
  const { handle: at } = made
  return handle(made, {
    // Every datagram that waits comes in one answer, as the browser sends them in batches.
    readable: new ReadableStream({
      async pull (controller) {
        const { value, bytes } = await ask('udp.read', { handle: at })
        if (value === 'end') { controller.close(); return }
        let from = 0
        for (const one of value) { controller.enqueue({ data: bytes.slice(from, from + one.length), address: one.address, port: one.port, family: one.family }); from += one.length }
      }
    }, { highWaterMark: 0 }),
    writable: new WritableStream({
      write: async ({ data, address, port }) => { ask('udp.write', { handle: at, address, port }, data).catch(() => {}) }
    }),
    refusals: new ReadableStream(),
    droppedInbound: 0,
    droppedOutbound: 0
  })
}

const net = {
  connect: async ({ signal, ...options }) => {
    const made = tcp(await value('net.connect', { options }))
    if (signal?.aborted === true) { await made.close(); throw Object.assign(new Error('closed'), { name: 'OrivonError', code: 'closed' }) }
    return made
  },
  listen: async ({ signal, ...options }) => server(await value('net.listen', { options })),
  udpBind: async ({ signal, ...options }) => udp(await value('net.udpBind', { options })),
  lookup: async ({ hostname }) => await value('net.lookup', { hostname }),
  localAddresses: async () => await value('net.localAddresses')
}

globalThis.orivon = {
  version: 1,
  fs,
  net,
  app: {
    grants: async () => (await (await fetch('/.well-known/orivon.json')).json().then((manifest) => Object.keys(manifest.capabilities))).map((capability) => ({ capability })),
    manifest: async () => await (await fetch('/.well-known/orivon.json')).json(),
    sourceRoot: async () => new URL('/', location.href).href
  }
}

// `<webview>` is the browser's own: here it holds a frame of plain HTML, and tab.mjs takes from the program's answers the
// headers that would refuse one.
if (window === window.top) {
  const show = (view) => {
    const frame = document.createElement('iframe')
    frame.style.cssText = 'width:100%;height:100%;border:0;display:block'
    view.loadURL = async (src) => {
      if (!await value('page.there', { url: src })) throw new Error('ERR_CONNECTION_REFUSED')
      await new Promise((resolve) => { frame.onload = resolve; frame.src = src })
      view.dispatchEvent(new Event('did-finish-load'))
    }
    view.style.cssText = 'display:block;width:100%;height:100%'
    frame.onload = () => { view.dispatchEvent(new Event('did-finish-load')) }
    view.append(frame)
  }
  new MutationObserver((changes) => { for (const change of changes) for (const node of change.addedNodes) if (node.localName === 'webview') show(node) })
    .observe(document, { childList: true, subtree: true })
}
