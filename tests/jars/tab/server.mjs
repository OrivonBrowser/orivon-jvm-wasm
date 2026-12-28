// The server a program of this test dials, by TCP and by UDP, and what reached it. The browser's test and run.mjs both use
// one that answers the same lines.
import { createServer } from 'node:net'
import { createSocket } from 'node:dgram'

export async function startServer () {
  const seen = { connections: 0, tcp: [], udp: [] }
  const tcp = createServer((socket) => {
    seen.connections++
    socket.on('error', () => {})
    socket.once('data', (data) => { seen.tcp.push(String(data)); socket.end('pong by TCP\n') })
  })
  const udp = createSocket('udp4')
  udp.on('message', (data, from) => { seen.udp.push(String(data)); udp.send('pong by UDP', from.port, from.address) })
  await new Promise((resolve) => { tcp.listen(0, '127.0.0.1', resolve) })
  await new Promise((resolve) => { udp.bind(0, '127.0.0.1', resolve) })
  return { tcp: tcp.address().port, udp: udp.address().port, seen, close: () => { tcp.close(); udp.close() } }
}
