// Recaf, a program that takes Java classes apart: a jar is opened, and one of its classes read as Java again.
import { join } from 'node:path'
import { readFileSync, writeFileSync } from 'node:fs'
export const jar = 'recaf-2.21.14-J8-jar-with-dependencies.jar'
export const args = ['--input', '/work/greeter.jar']
export const screen = { width: 1250, height: 850 }
export const seconds = 100
export const tab = false
export const vm = ['-Xlog:exceptions=info:file=/work/exceptions.log']

// Recaf's main thread has a timer show the dialog two seconds later, and starts JavaFX meanwhile. A computer that takes
// longer has no JavaFX by then: Platform.runLater throws in the timer's thread, Recaf drops that in silence, and no dialog
// ever comes, on desktop Java too. Only what Java says of that exception excuses a missing dialog: any other one is ours.
let log
const cameTooEarly = () => {
  const thrown = readFileSync(log, 'utf8').split('\n[').join(' ').split('Exception <')
  return thrown.some((each) => each.includes('Toolkit not initialized') && each.includes('lambda$runJfxDelayed$'))
}

export function prepare (folder, desktop) {
  log = join(folder, 'exceptions.log')
  const source = join(folder, 'Greeter.java')
  writeFileSync(source, `package greet;

public class Greeter {
    private final String name;

    public Greeter(String name) { this.name = name; }

    public String greet(int times) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < times; i++) text.append("Hello, ").append(name).append('!');
        return text.toString();
    }
}
`)
  desktop('javac', '--release', '8', '-nowarn', '-d', join(folder, 'classes'), source)
  desktop('jar', '--create', '--file', join(folder, 'greeter.jar'), '-C', join(folder, 'classes'), '.')
}

export async function steps (desk, java) {
  const win = await desk.window('Recaf | greeter.jar')
  const shown = async () => (await desk.list()).some((w) => w.title === 'Welcome to Recaf')
  if (await desk.until(async () => await shown() ? 'dialog' : cameTooEarly() && 'none', 'the dialog "Welcome to Recaf"') === 'dialog') {
    const welcome = await desk.window('Welcome to Recaf')
    await desk.quiet(1500, 10)
    await desk.click(welcome, 212, 202)
    await desk.closed(welcome)
  } else {
    console.log('  --   Recaf asked for its dialog before it had started JavaFX: it shows none')
    await desk.quiet(1500, 10)
  }
  await desk.click(win, 33, 94)
  await desk.picture(win, 'recaf-open')
  await desk.click(win, 47, 116)
  await desk.picture(win, 'recaf-package')
  await desk.click(win, 100, 138, { count: 2 })
  if (desk.record) await desk.quiet(9000, 40)
  await desk.picture(win, 'recaf-class')
}
