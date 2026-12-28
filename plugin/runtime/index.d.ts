import type { ChildProcess, SpawnOptions } from 'node:child_process'

export interface JavaOptions extends Omit<SpawnOptions, 'shell'> {
  /** An element the program's windows are drawn in, or `true` for one over the whole page. */
  windows?: boolean | HTMLElement
}

/** Starts Java in the page, as `child_process.spawn('java', args, options)` does; descriptor 3 is `stdio[3]`. */
export declare function java (args?: readonly string[], options?: JavaOptions): ChildProcess
