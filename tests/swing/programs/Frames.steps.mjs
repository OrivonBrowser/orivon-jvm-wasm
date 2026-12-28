export async function steps (desk, java) {
  const one = await desk.window('One'), two = await desk.window('Two')
  await java.printed('Two active')
  await desk.picture(two, 'two')
  await desk.click(one, 60, 100)
  await java.printed('One active')
  // Everything is marked and copied; the other window reads it.
  await desk.key('a', 'Control')
  await desk.key('c', 'Control')
  await desk.picture(one, 'one-marked')
  await desk.click(two, 160, 50)
  await java.printed('clipboard first line')
  await java.printed('second line')
  // Text from the page's side.
  await desk.click(one, 60, 100)
  await desk.paste('from the page')
  await desk.picture(one, 'one-pasted')
  // The menu is longer than its window: a window of its own.
  await desk.press(one, 100, 100, 3, 1)
  const menu = await desk.popup()
  await desk.picture(menu, 'one-menu')
  await desk.click(menu, 20, menu.height - 10)
  await java.printed('menu zeta')
  // AWT's own components.
  await desk.click(two, 226, 50, { count: 2 })
  await desk.type('new')
  await desk.key('Enter')
  await java.printed('old new')
  await desk.picture(two, 'two-used')
  // A file is chosen by its name; a tab has not this one.
  if (!desk.inTab) {
    await desk.click(two, 80, 50)
    const chooser = await desk.window('Open')
    await desk.picture(chooser, 'chooser')
    await desk.type('/work/letter.txt')
    await desk.key('Enter')
    await java.printed('chosen /work/letter.txt')
  }
  if (desk.setState) {
    await desk.setState(two, 6)
    await java.printed('Two state 6 1000x700')
    await desk.setState(two, 0)
    await java.printed('Two state 0 300x160')
    await desk.setState(two, 1)
    await java.printed('Two minimised')
    await desk.setState(two, 0)
    await java.printed('Two restored')
    await desk.reshape(one, 10, 10, 260, 180)
    await desk.picture(one, 'one-larger')
  }
  await desk.close(one)
  await java.printed('One closing')
  await desk.close(two)
  // The last window is gone, and with it Java.
  await java.exited(0)
}
