// echo.mjs <port>: an echo server in a process of its own, which tells of each time its own loop stood still.
import { createServer } from 'node:net'
let last = performance.now()
setInterval(() => { const now = performance.now(); if (now - last > 400) console.log(`the echo stood still for ${Math.round(now - last)} ms`); last = now }, 20)
createServer((s) => { s.setNoDelay(true); s.on('error', () => {}); s.on('data', (d) => { s.write(d) }) }).listen(Number(process.argv[2]), '127.0.0.1')
