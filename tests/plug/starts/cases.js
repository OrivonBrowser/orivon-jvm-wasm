// Every way to start Java from code, run by desktop Node (the expected answers) and by the page of a built site (ours).
export function makeCases ({ cp, fs, java, base }) {
  const env = () => ({ ...process.env })
  const clip = (s) => { s = String(s ?? ''); return s.length > 600 ? `${s.slice(0, 250)}...(${s.length} chars)...${s.slice(-150)}` : s }
  const J = ['-jar', 'site.jar']
  /** A child to its end. */
  function end (child, { input, onData, keep = true, stopAfter = 60000 } = {}) {
    return new Promise((resolve) => {
      let out = '', err = '', outN = 0, errN = 0, error, timer
      const done = (code, signal) => { clearTimeout(timer); resolve({ code, signal, out: keep ? clip(out) : outN, err: keep ? clip(err) : errN, ...(error ? { error } : {}) }) }
      timer = setTimeout(() => { error = 'TIMEOUT'; child.kill('SIGKILL'); done(null, null) }, stopAfter)
      child.stdout?.on('data', (d) => { outN += d.length; if (keep) out += d; onData?.(child, String(d)) })
      child.stderr?.on('data', (d) => { errN += d.length; if (keep) err += d })
      child.on('error', (e) => { error = `${e.code ?? ''} ${e.message}`; if (child.pid === undefined) done(null, null) })
      child.on('close', done)
      if (input !== undefined) child.stdin.end(input)
    })
  }
  const wait = (ms) => new Promise((r) => setTimeout(r, ms))
  const cbRun = (fn) => new Promise((resolve) => { try { const c = fn((e, so, se) => resolve({ code: e ? e.code : 0, signal: e?.signal ?? null, out: clip(so), err: clip(se), ...(e && typeof e.code === 'string' ? { error: e.message.slice(0, 300) } : {}) })); if (c === undefined) {} } catch (e) { resolve({ threw: `${e.code ?? ''} ${e.message}`.slice(0, 300) }) } })
  const tryIt = async (fn) => { try { return await fn() } catch (e) { return { threw: `${e.code ?? e.name ?? ''} ${e.message}`.slice(0, 400) } } }
  const spawnJ = (args, o) => cp.spawn('java', args, o)
  const c = {}
  c.args = () => end(spawnJ([...J, 'args', 'a b', '', 'q"uote', "s'q", '$HOME', '*', 'é日☃', 'back\\slash', '--x=y z', '-Dnot.a.prop=1']))
  c.execFile = () => cbRun((cb) => cp.execFile('java', [...J, 'args', 'one', 'two'], cb))
  c.execFilePromise = () => tryIt(async () => { const { promisify } = await import('util'); const r = await promisify(cp.execFile)('java', [...J, 'args', 'p']); return { out: clip(r.stdout), err: clip(r.stderr) } })
  c.execFilePromiseFail = () => tryIt(async () => { const { promisify } = await import('util'); try { await promisify(cp.execFile)('java', [...J, 'exit', '7']); return { no: 1 } } catch (e) { return { code: e.code, killed: e.killed, signal: e.signal, out: e.stdout, err: e.stderr, cmd: String(e.cmd).replace(/^.*java /, 'java ') } } })
  c.execFileEncodingNull = () => cbRun((cb) => cp.execFile('java', [...J, 'args', 'é'], { encoding: 'buffer' }, (e, so, se) => cb(e, `${so.constructor.name} ${so.length}`, String(se))))
  c.execFileMaxBuffer = () => cbRun((cb) => cp.execFile('java', [...J, 'flood', '2'], cb))
  c.execFileMaxBufferBig = () => cbRun((cb) => cp.execFile('java', [...J, 'flood', '2'], { maxBuffer: 4 << 20 }, cb))
  c.execFileTimeout = () => cbRun((cb) => cp.execFile('java', [...J, 'sleep', '60000'], { timeout: 8000 }, cb))
  c.exec = () => cbRun((cb) => cp.exec('java -jar site.jar args "a b" \'$HOME\' c\\ d', cb))
  c.execHome = () => cbRun((cb) => cp.exec('"$JAVA_HOME/bin/java" -jar site.jar args ok', cb))
  c.execHomeBrace = () => cbRun((cb) => cp.exec('${JAVA_HOME}/bin/java -jar site.jar args ok', cb))
  c.execEnv = () => cbRun((cb) => cp.exec('FOO=bar BAZ="q r" java -jar site.jar env FOO BAZ', cb))
  c.execCd = () => cbRun((cb) => cp.exec('cd sub && java -jar ../site.jar cwd', cb))
  c.exec2to1 = () => cbRun((cb) => cp.exec('java -jar site.jar both 2>&1', (e, so, se) => cb(e, `${so.split('\n').length} ${so.slice(0, 40)}`, se)))
  c.execPipe = () => cbRun((cb) => cp.exec('java -jar site.jar args x | cat', cb))
  c.execRedirect = () => cbRun((cb) => cp.exec('java -jar site.jar args x > out.txt', cb))
  c.execSemi = () => cbRun((cb) => cp.exec('java -version; echo after', cb))
  c.execOtherFirst = () => cbRun((cb) => cp.exec('echo before && java -jar site.jar args x', cb))
  c.execAbsent = () => cbRun((cb) => cp.exec('javac -version', cb))
  c.execEnvPrefixShell = () => cbRun((cb) => cp.exec('echo $JAVA_HOME | sed s/.*/present/', cb))
  c.execNewline = () => cbRun((cb) => cp.exec('java -jar site.jar args a\n', cb))
  c.execPromise = () => tryIt(async () => { const { promisify } = await import('util'); const r = await promisify(cp.exec)('java -jar site.jar args ep'); return { out: clip(r.stdout), err: clip(r.stderr) } })
  c.spawnShell = () => tryIt(() => end(cp.spawn('java -jar site.jar args "x y"', { shell: true })))
  c.spawnShellArgs = () => tryIt(() => end(cp.spawn('java', ['-jar', 'site.jar', 'args', 'x'], { shell: '/bin/sh' })))
  c.fork = () => tryIt(async () => { const child = cp.fork('site.jar', []); return await end(child) })
  c.forkJava = () => tryIt(async () => { const child = cp.fork('java', ['-version']); return await end(child) })
  c.spawnSync = () => tryIt(() => { const r = cp.spawnSync('java', ['-version'], { encoding: 'utf8' }); return { status: r.status, err: clip(r.stderr), error: r.error?.message } })
  c.execSync = () => tryIt(() => ({ out: clip(cp.execSync('java -version 2>&1', { encoding: 'utf8' })) }))
  c.execFileSync = () => tryIt(() => ({ out: clip(cp.execFileSync('java', ['-version'], { encoding: 'utf8' })) }))
  c.javaHomeAbs = () => end(cp.spawn(`${process.env.JAVA_HOME}/bin/java`, [...J, 'args', 'abs']))
  c.javaHomeEnv = () => Promise.resolve({ set: !!process.env.JAVA_HOME })
  // An app that looks for Java before it starts it: what Node's fs, a shell and the PATH answer.
  const inHome = (path) => `${process.env.JAVA_HOME}/${path}`
  c.javaHomeExists = () => tryIt(async () => ({ home: fs.existsSync(process.env.JAVA_HOME), bin: fs.existsSync(inHome('bin/java')), release: fs.existsSync(inHome('release')) }))
  c.javaHomeJavac = () => tryIt(async () => ({ javac: fs.existsSync(inHome('bin/javac')) }))
  c.javaHomeStat = () => tryIt(async () => { fs.accessSync(inHome('bin/java'), fs.constants.X_OK); return { file: fs.statSync(inHome('bin/java')).isFile(), folder: fs.statSync(inHome('bin')).isDirectory(), listed: fs.readdirSync(inHome('bin')).includes('java') } })
  c.javaHomeLater = () => tryIt(async () => { await fs.promises.access(inHome('bin/java'), fs.constants.X_OK); return { listed: (await fs.promises.readdir(process.env.JAVA_HOME)).includes('release') } })
  c.javaHomeRelease = () => tryIt(async () => ({ version: /^JAVA_VERSION="(\d+)/m.exec(fs.readFileSync(inHome('release'), 'utf8'))?.[1] }))
  c.shellTest = () => cbRun((cb) => cp.exec('test -x "$JAVA_HOME/bin/java" && echo there || echo missing', cb))
  c.shellList = () => cbRun((cb) => cp.exec('ls "$JAVA_HOME/bin" | grep -c "^java$"', cb))
  c.shellFind = () => cbRun((cb) => cp.exec('command -v java > /dev/null && echo found || echo none', cb))
  c.shellWhich = () => cbRun((cb) => cp.exec('which java > /dev/null && echo found || echo none', cb))
  c.javaFindsJava = () => end(spawnJ([...J, 'start', 'java', '-jar', 'site.jar', 'args', 'inner']))
  c.javaw = () => end(cp.spawn('javaw', [...J, 'args', 'w']))
  c.relBin = () => end(cp.spawn('jre/bin/java', [...J, 'args', 'rel']))
  c.otherBin = () => end(cp.spawn('/nonexistent/bin/java', [...J, 'args', 'none']))
  c.javac = () => end(cp.spawn('javac', ['-version']))
  c.version = () => end(spawnJ(['-version']))
  c.versionLong = () => end(spawnJ(['--version']))
  c.help = () => end(spawnJ(['-help']))
  c.noArgs = () => end(spawnJ([]))
  c.badOption = () => end(spawnJ(['-Xnonsense', '-version']))
  c.noJar = () => end(spawnJ(['-jar', 'nothere.jar']))
  c.noClass = () => end(spawnJ(['NoSuchClass']))
  c.showSettings = () => end(spawnJ(['-XshowSettings:properties', '-version']), {})
  c.cpTwo = () => end(spawnJ(['-cp', 'lib/app.jar:lib/util.jar', 'App']))
  c.cpStar = () => end(spawnJ(['-cp', 'lib/*', 'App']))
  c.cpStarQuoted = () => cbRun((cb) => cp.exec("java -cp 'lib/*' App", cb))
  c.cpEnv = () => end(spawnJ(['App'], { env: { ...env(), CLASSPATH: 'lib/app.jar:lib/util.jar' } }))
  c.manifestClassPath = () => end(spawnJ(['-jar', 'lib/cp.jar']))
  c.module = () => end(spawnJ(['-m', 'jdk.compiler/com.sun.tools.javac.Main', '-version']))
  c.moduleBad = () => end(spawnJ(['-m', 'no.such/Main']))
  c.argfile = () => end(spawnJ(['@argfile']))
  c.sourceFile = () => end(spawnJ(['Single.java', 'a', 'b']), { stopAfter: 120000 })
  c.sourceRel = () => end(spawnJ(['sub/Single.java', 'c'], {}), { stopAfter: 120000 })
  c.javaToolOptions = () => end(spawnJ([...J, 'prop', 'from.tool'], { env: { ...env(), JAVA_TOOL_OPTIONS: '-Dfrom.tool=yes' } }))
  c.jdkJavaOptions = () => end(spawnJ([...J, 'prop', 'from.jdk'], { env: { ...env(), JDK_JAVA_OPTIONS: '-Dfrom.jdk=yes' } }))
  c.underJavaOptions = () => end(spawnJ([...J, 'prop', 'from.u'], { env: { ...env(), _JAVA_OPTIONS: '-Dfrom.u=yes' } }))
  c.envPassed = () => end(spawnJ([...J, 'env', 'MINE', 'HOME_SET'], { env: { ...env(), MINE: 'é x=y' } }))
  c.envOnly = () => end(spawnJ([...J, 'env', 'ONLY', 'MINE'], { env: { ONLY: '1' } }))
  c.envUndefined = () => end(spawnJ([...J, 'env', 'U'], { env: { ...env(), U: undefined } }))
  c.cwdSub = () => end(spawnJ(['-jar', '../site.jar', 'cwd'], { cwd: 'sub' }))
  c.cwdBad = () => tryIt(() => end(spawnJ([...J, 'cwd'], { cwd: 'nothere' })))
  c.xmx = () => end(spawnJ(['-Xmx64m', ...J, 'mem']))
  c.memDefault = () => end(spawnJ([...J, 'mem']))
  c.stdinInteractive = () => { let step = 0; return end(spawnJ([...J, 'lines']), { onData: (child, d) => { if (d.includes('ready') && step === 0) { step = 1; child.stdin.write('one\n') } else if (d.includes('got one') && step === 1) { step = 2; child.stdin.write('two é\n'); child.stdin.write('stop\n') } } }) }
  c.stdinNeverEnded = () => end(spawnJ([...J, 'args', 'noread']))
  c.stdinEnd = () => end(spawnJ([...J, 'cat']), { input: 'abc\ndef' })
  c.stdinEmpty = () => end(spawnJ([...J, 'cat']), { input: '' })
  c.stdinBig = () => end(spawnJ([...J, 'count']), { input: 'x'.repeat(20 << 20), stopAfter: 200000 })
  c.flood = () => end(spawnJ([...J, 'flood', '100']), { keep: false, stopAfter: 500000 })
  c.floodUnread = () => new Promise((resolve) => { const child = spawnJ([...J, 'flood', '20']); const t = setTimeout(() => { child.kill(); resolve({ result: 'still running after 90 s, nobody reads' }) }, 90000); child.on('exit', (code) => { clearTimeout(t); resolve({ exit: code }) }) })
  c.floodIgnored = () => end(spawnJ([...J, 'flood', '20'], { stdio: 'ignore' }), { stopAfter: 200000 })
  c.floodSlowReader = () => new Promise((resolve) => { const child = spawnJ([...J, 'flood', '20']); let n = 0; child.stdout.on('data', (d) => { n += d.length; child.stdout.pause(); setTimeout(() => child.stdout.resume(), 1) }); child.stderr.resume(); const t = setTimeout(() => { child.kill(); resolve({ result: 'timeout', n }) }, 300000); child.on('close', (code) => { clearTimeout(t); resolve({ code, n }) }) })
  c.both = () => end(spawnJ([...J, 'both']), { keep: false })
  for (const n of ['0', '1', '2', '3', '42', '130', '143', '255', '256', '-1']) c[`exit${n}`] = () => end(spawnJ([...J, 'exit', n]))
  c.halt = () => end(spawnJ([...J, 'halt', '5']))
  c.throwIt = () => end(spawnJ([...J, 'throw']))
  c.errorIt = () => end(spawnJ([...J, 'error']))
  for (const sig of ['SIGTERM', 'SIGINT', 'SIGHUP', 'SIGKILL', 'SIGQUIT', 'SIGUSR1', 'SIGUSR2', undefined, 15, 9]) {
    c[`kill_${sig}`] = () => { let sent = false; let answered; let child; const p = end(child = spawnJ([...J, 'sleep', '30000']), { onData: (ch, d) => { if (!sent && d.includes('sleeping')) { sent = true; answered = ch.kill(sig) } } }); return p.then((r) => ({ ...r, answered, killed: child.killed, exitCode: child.exitCode, signalCode: child.signalCode })) }
  }
  c.kill0 = () => { let answered; let sent = false; return end(spawnJ([...J, 'sleep', '3000']), { onData: (ch, d) => { if (!sent) { sent = true; answered = ch.kill(0) } } }).then((r) => ({ ...r, answered })) }
  c.killEarly = () => { const child = spawnJ([...J, 'sleep', '30000']); const k = child.kill(); return end(child).then((r) => ({ ...r, k })) }
  c.killAfterEnd = () => { const child = spawnJ([...J, 'args', 'x']); return end(child).then((r) => ({ ...r, k: child.kill() })) }
  c.abort = () => { const ac = new AbortController(); setTimeout(() => ac.abort(), 8000); return end(spawnJ([...J, 'sleep', '30000'], { signal: ac.signal })) }
  c.timeoutOpt = () => end(spawnJ([...J, 'sleep', '30000'], { timeout: 8000 }))
  c.detachedUnref = () => { const child = spawnJ([...J, 'args', 'd'], { detached: true, windowsHide: true }); child.unref(); child.ref(); return end(child) }
  c.enc = () => end(spawnJ([...J, 'enc']))
  c.encLang = () => end(spawnJ([...J, 'enc'], { env: { ...env(), LANG: 'C', LC_ALL: 'C' } }))
  c.writeRead = () => end(spawnJ([...J, 'write', 'made.txt'])).then((r) => ({ ...r, js: tryRead('made.txt') }))
  c.jsWriteJavaRead = () => tryIt(async () => { fs.writeFileSync('fromjs.txt', 'from js\n'); return await end(spawnJ([...J, 'read', 'fromjs.txt'])) })
  c.readOnlyShipped = () => end(spawnJ([...J, 'write', 'marker.txt']))
  c.stdioInherit = () => end(spawnJ([...J, 'args', 'inherited'], { stdio: 'inherit' }))
  c.stdioIgnore = () => end(spawnJ([...J, 'both'], { stdio: 'ignore' })).then((r) => r)
  c.stdioMixed = () => end(spawnJ([...J, 'args', 'm'], { stdio: ['ignore', 'pipe', 'ignore'] }))
  c.stdioArrayInherit = () => end(spawnJ([...J, 'args', 'm2'], { stdio: ['pipe', 'inherit', 'inherit'] }))
  c.stdioIgnoreStdin = () => end(spawnJ([...J, 'cat'], { stdio: ['ignore', 'pipe', 'pipe'] }))
  c.pipeJava = () => new Promise((resolve) => { const a = spawnJ([...J, 'flood', '3']); const b = spawnJ([...J, 'count']); a.stdout.pipe(b.stdin); a.stderr.resume(); end(b, { stopAfter: 200000 }).then(resolve) })
  c.pipeToCat = () => new Promise((resolve) => { const a = spawnJ([...J, 'args', 'p1', 'p2']); const b = cp.spawn('cat', []); a.stdout.pipe(b.stdin); a.stderr.resume(); end(b).then(resolve) })
  c.pipeFromEcho = () => new Promise((resolve) => { const a = cp.spawn('echo', ['from echo']); const b = spawnJ([...J, 'cat']); a.stdout.pipe(b.stdin); end(b).then(resolve) })
  c.parallel = () => Promise.all([1, 2, 3, 4].map((i) => end(spawnJ([...J, 'args', String(i)])))).then((r) => ({ all: r.map((x) => `${x.code}:${x.out.trim()}`) }))
  c.eventOrder = () => new Promise((resolve) => { const got = []; const child = spawnJ([...J, 'args', 'ev']); got.push(`pid ${typeof child.pid}`); child.on('spawn', () => got.push('spawn')); child.stdout.on('data', () => got.push('data')); child.stderr.resume(); child.on('exit', () => got.push('exit')); child.on('close', () => { got.push('close'); resolve({ got: got.join(',') }) }) })
  if (java) {
    // A program of the site's own, built by make.sh from there.c.
    c.java_programLooks = () => end(cp.spawn('/public/there.wasm', [inHome('bin/java')]))
    c.java_basic = () => end(java([...J, 'args', 'from', 'java()']))
    c.java_env = () => end(java([...J, 'env', 'K'], { env: { K: 'v' } }))
    c.java_cwd = () => end(java(['-jar', '../site.jar', 'cwd'], { cwd: 'sub' }))
    c.java_stdio_fd3 = () => new Promise((resolve) => { const child = java([...J, 'args', 'fd3']); const has = child.stdio.length; end(child).then((r) => resolve({ ...r, has })) })
    c.java_noargs = () => end(java())
    c.java_ignore = () => end(java([...J, 'args', 'ig'], { stdio: 'ignore' }))
  }
  function tryRead (p) { try { return fs.readFileSync(p, 'utf8') } catch (e) { return e.code } }
  return c
}
