// What `import { java } from 'orivon-jvm-wasm'` loads where no build of orivon-sdk took its place (a site another bundler
// built without the SDK's plugin, or `node`).
import { NOT_BUILT } from './java.js'

export function java () {
  throw new Error(NOT_BUILT)
}
