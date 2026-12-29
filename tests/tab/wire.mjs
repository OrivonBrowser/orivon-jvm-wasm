// What client.mjs and serve.mjs say to each other: one JSON value a line, over a loopback connection.

/** Resolves once there is room for more. */
export function send (socket, message) {
  if (socket.destroyed || socket.writableEnded) return Promise.resolve()
  if (socket.write(`${JSON.stringify(message)}\n`)) return Promise.resolve()
  return new Promise((resolve) => {
    const done = () => { socket.off('drain', done); socket.off('close', done); resolve() }
    socket.on('drain', done)
    socket.on('close', done)
  })
}

export function lines (socket, heard) {
  let kept = []
  socket.on('data', (data) => {
    let from = 0
    for (let at = data.indexOf(10); at >= 0; at = data.indexOf(10, from)) {
      kept.push(data.subarray(from, at))
      const line = Buffer.concat(kept).toString('utf8')
      kept = []
      from = at + 1
      heard(JSON.parse(line))
    }
    if (from < data.length) kept.push(data.subarray(from))
  })
}
