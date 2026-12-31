// The folder `process.env.JAVA_HOME` names in the page. Java itself is given to its program alone (`inPage.files`), so an app, a
// shell line or another program that looks for Java before starting it would find nothing. A small folder that says where Java is
// stands in the site's own files for them: `bin/java`, `release`, `lib`. A Java that is started never sees it (java.js, startOf).

/** Where the shim has the app's files (orivon-shim, VIRTUAL_ROOT): a file a program is given stands below it. */
export const APP_FILES = '/orivon/app'

/** Where it is, for the page and for a program the site starts: both know the site's files by this path. */
export const LAID_HOME = `${APP_FILES}/.orivon-jvm/java`

/** What `bin/java` is there: found and executable, and no Java. The page answers a start of it before anything reads it. */
const SCRIPT = `#!/bin/sh
echo "java: Java is started by the page's code (spawn, execFile, exec), not from a shell or by another program" >&2
exit 126
`

/**
 * Lays the folder, once for each build of Java, and answers its path. Before the site may store files nothing can be laid, and
 * nothing is said: a start of Java says why it cannot be.
 */
export function layHome (data, fs) {
  const mark = `${LAID_HOME}/lib/.laid-${data.program.sha256.slice(0, 16)}`
  try {
    if (!fs.existsSync(mark)) {
      for (const folder of ['bin', 'lib']) fs.mkdirSync(`${LAID_HOME}/${folder}`, { recursive: true })
      if (data.release !== undefined) fs.writeFileSync(`${LAID_HOME}/release`, data.release)
      for (const name of ['java', 'javaw']) {
        fs.writeFileSync(`${LAID_HOME}/bin/${name}`, SCRIPT)
        fs.chmodSync(`${LAID_HOME}/bin/${name}`, 0o755)
      }
      // Last: a page closed before it leaves a folder the next one lays again.
      fs.writeFileSync(mark, '')
    }
  } catch {}
  return LAID_HOME
}

/** `env` for a Java: the folder's place in its PATH is Java's own, where a program that starts `java` by name finds the real one. */
export const ownPath = (path, home) => path.split(':').map((folder) => (folder === `${LAID_HOME}/bin` ? `${home}/bin` : folder)).join(':')
