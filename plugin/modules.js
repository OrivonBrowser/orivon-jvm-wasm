// @ts-check
// The modules the build writes into the plugin's scratch, which take the place of the app's imports: the data of this
// site written into them.
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const runtime = (name) => JSON.stringify(fileURLToPath(new URL(`./runtime/${name}`, import.meta.url)))

const javaModule = (data) => `import { spawn } from 'child_process'
import { promises } from 'fs'
import { createJava } from ${runtime('java.js')}
import { showWindows } from ${runtime('windows.js')}
export const java = createJava(${JSON.stringify(data)}, spawn, showWindows, promises)
`

const childProcessModule = (data) => `import real from 'child_process'
import { promises } from 'fs'
import { wrapChildProcess } from ${runtime('child-process.js')}
import { showWindows } from ${runtime('windows.js')}
const wrapped = wrapChildProcess(real, ${JSON.stringify(data)}, showWindows, promises)
export * from 'child_process'
export const { spawn, execFile, exec, spawnSync, execSync, execFileSync } = wrapped
export default wrapped
`

/** Writes the two modules for `data` (null before a build), only where their text changes, and answers their files. */
export function writeModules (scratch, data) {
  mkdirSync(scratch, { recursive: true })
  const write = (name, text) => {
    const file = join(scratch, name)
    if (!existsSync(file) || readFileSync(file, 'utf8') !== text) writeFileSync(file, text)
    return file
  }
  return { java: write('java.js', javaModule(data)), childProcess: write('child-process.js', childProcessModule(data)) }
}
