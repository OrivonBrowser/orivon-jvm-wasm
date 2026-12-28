// Read by the build (settings.js) and by the page: "show": "http://localhost:7657/".

/** The page of its own web server a program is shown by: its port and the path below it. */
export function webPage (show) {
  let url
  try {
    url = new URL(show)
  } catch {
    return undefined
  }
  const loopback = url.hostname === 'localhost' || url.hostname === '127.0.0.1' || url.hostname === '[::1]' || url.hostname.endsWith('.localhost')
  if (url.protocol !== 'http:' || !loopback || url.port === '' || Number(url.port) < 1024) return undefined
  return { port: Number(url.port), path: `${url.pathname}${url.search}` }
}

/** Its address in the frame, at a name of its own. Written out: a path that begins with two slashes would name another computer to `new URL(path, base)`. */
export const frameAddress = ({ port, path }) => `http://app.localhost:${String(port)}${path}`
