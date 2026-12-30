// Lets plain Node run Orivon's own test helpers, which are TypeScript written for vitest: `node --import ./orivon-hooks.mjs`, with ORIVON the browser's checkout.
import { existsSync } from 'node:fs'
import { registerHooks } from 'node:module'
import { fileURLToPath } from 'node:url'

const EXPECT = `data:text/javascript,${encodeURIComponent(`
import { isDeepStrictEqual } from 'node:util'
const fail = (what, got, wanted) => { throw new Error((what ?? 'expected') + ': got ' + JSON.stringify(got) + ', wanted ' + JSON.stringify(wanted)) }
export const expect = (got, what) => ({
  toBe (wanted) { if (!Object.is(got, wanted)) fail(what, got, wanted) },
  toEqual (wanted) { if (!isDeepStrictEqual(got, wanted)) fail(what, got, wanted) },
  toMatchObject (wanted) { for (const key of Object.keys(wanted)) if (!isDeepStrictEqual(got[key], wanted[key])) fail(what, got, wanted) },
  toBeDefined () { if (got === undefined) fail(what, got, 'something') }
})`)}`

registerHooks({
  resolve (specifier, context, next) {
    if (specifier === 'vitest') return { url: EXPECT, shortCircuit: true }
    if (specifier.startsWith('.') && specifier.endsWith('.js') && context.parentURL?.startsWith('file:')) {
      const ts = new URL(`${specifier.slice(0, -3)}.ts`, context.parentURL)
      if (existsSync(fileURLToPath(ts))) return next(ts.href, context)
    }
    if (specifier.endsWith('.json')) return { ...next(specifier, { ...context, importAttributes: { type: 'json' } }), importAttributes: { type: 'json' } }
    return next(specifier, context)
  }
})
