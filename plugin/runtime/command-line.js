// The line of `exec('java -jar app.jar')`, read without a shell: no program of a shell can start Java (the shell looks for
// files of the site), so a line that is one start of Java is made a start, and one that needs a shell around Java is refused
// by name. Every other line goes to the shim's own shell.
import { isJava } from './java.js'

/** The operators after which the next word is a command. */
const STARTS = /^(?:\|\|?|&&?|;|\()$/

const OPERATOR = /^(?:\|\|?|&&?|;|\d?>>?(?:&\d)?|<|\(|\))/

/**
 * The words of a line. `operators` are the shell's own, by the index of the word before which they stand. A `$NAME` is read
 * from `env`; `$(` and backquotes are kept as an operator, since only a shell can answer them.
 */
export function tokenize (line, env) {
  const words = []
  const operators = []
  let word = ''
  let open = false
  let at = 0
  const end = () => { if (open) words.push(word); word = ''; open = false }
  const variable = () => {
    const found = /^\$(?:\{([A-Za-z_]\w*)\}|([A-Za-z_]\w*))/.exec(line.slice(at))
    if (found === null) return undefined
    at += found[0].length
    return env[found[1] ?? found[2]] ?? ''
  }
  while (at < line.length) {
    const char = line[at]
    if (char === ' ' || char === '\t' || char === '\n') { end(); at += 1; continue }
    if (char === "'") {
      const close = line.indexOf("'", at + 1)
      if (close === -1) return { words, operators: [{ before: words.length, text: "'" }] }
      word += line.slice(at + 1, close)
      open = true
      at = close + 1
      continue
    }
    if (char === '"') {
      at += 1
      open = true
      while (at < line.length && line[at] !== '"') {
        if (line[at] === '\\' && '"\\$`'.includes(line[at + 1])) { word += line[at + 1]; at += 2; continue }
        const value = line[at] === '$' ? variable() : undefined
        if (value !== undefined) { word += value; continue }
        if (line[at] === '`' || line.startsWith('$(', at)) operators.push({ before: words.length, text: '$(' })
        word += line[at]
        at += 1
      }
      at += 1
      continue
    }
    if (char === '\\') { word += line[at + 1] ?? ''; open = true; at += 2; continue }
    if (char === '$') {
      const value = variable()
      if (value !== undefined) { word += value; open = true; continue }
    }
    if (char === '`' || line.startsWith('$(', at)) { operators.push({ before: words.length, text: '$(' }); at += 1; continue }
    // `2>&1` begins with a digit that is a word of its own only where it stands alone.
    const operator = OPERATOR.exec(line.slice(at))
    if (operator !== null && (!/^\d/.test(operator[0]) || !open)) {
      end()
      operators.push({ before: words.length, text: operator[0] })
      at += operator[0].length
      continue
    }
    word += char
    open = true
    at += 1
  }
  end()
  return { words, operators }
}

/**
 * The start of Java a line makes: `{ command, args, cwd, env, merge }`, `{ refused }` for Java with something only a shell
 * does, or undefined where the line starts no Java. Read: `NAME=value` before the command, `cd <folder> &&`, `2>&1`.
 */
export function javaLine (line, env) {
  const { words, operators } = tokenize(line, env)
  let from = 0
  let cwd
  if (words[0] === 'cd' && words.length > 2 && operators[0]?.before === 2 && operators[0].text === '&&') {
    cwd = words[1]
    from = 2
  }
  const own = {}
  while (from < words.length && /^[A-Za-z_]\w*=/.test(words[from])) {
    const at = words[from].indexOf('=')
    own[words[from].slice(0, at)] = words[from].slice(at + 1)
    from += 1
  }
  if (!isJava(words[from])) {
    // Java behind another command of the line would otherwise reach the shim's shell, which finds no `java`.
    const later = operators.find((operator) => STARTS.test(operator.text) && isJava(words.slice(operator.before).find((word) => !/^[A-Za-z_]\w*=/.test(word))))
    return later === undefined ? undefined : { refused: later.text }
  }
  const rest = operators.filter((operator) => !(operator.before === 2 && from >= 2 && cwd !== undefined && operator.text === '&&'))
  const merge = rest.length === 1 && rest[0].text === '2>&1'
  if (rest.length > 0 && !merge) return { refused: rest[0].text }
  return { command: words[from], args: words.slice(from + 1), ...(cwd === undefined ? {} : { cwd }), env: own, merge }
}
