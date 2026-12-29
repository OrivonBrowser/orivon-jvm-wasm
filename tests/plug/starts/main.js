import * as cp from 'child_process'
import * as fs from 'fs'
import { java } from 'orivon-jvm-wasm'
import { makeCases, probes } from './cases.js'
const c = makeCases({ cp: cp.default ?? cp, fs: fs.default ?? fs, java, base: process.cwd() })
Object.assign(c, probes({ cp: cp.default ?? cp, fs: fs.default ?? fs }))
const results = {}
globalThis.names = () => Object.keys(c)
globalThis.runCase = (name) => { c[name]().then((r) => { results[name] = r }, (e) => { results[name] = { threw: `${e.code ?? ''} ${e.message}`.slice(0, 500) } }) }
globalThis.resultOf = (name) => results[name]
document.getElementById('ready').textContent = 'Ready'
