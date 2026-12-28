// Numbers, for a person.
export const screen = { width: 1280, height: 800 }
export const vm = ['--add-exports=java.desktop/sun.awt.wasm=ALL-UNNAMED']
export async function steps (desk, java) {
  await java.exited(0, 100)
  console.log(java.errors().split('\n').filter((l) => / ms each/.test(l)).map((l) => `  ${l}`).join('\n'))
}
