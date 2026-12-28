// @ts-check
// A finding of the plugin, as orivon-sdk prints it.

/** @param {'problem'|'warning'|'hint'} level */
const finding = (level) => (file, what) => ({ level, file, what })

export const problem = finding('problem')
export const warning = finding('warning')
export const hint = finding('hint')
