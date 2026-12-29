// Loaded before Orivon's own main script (electron -r): the driver's words are run in the main process, which is a module and has no `require`.
globalThis.lifeRequire = require
