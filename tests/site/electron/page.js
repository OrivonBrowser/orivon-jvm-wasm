const output = document.getElementById('output')
window.program.heard((text) => { output.textContent += text })
document.getElementById('input').addEventListener('submit', (event) => {
  event.preventDefault()
  window.program.line(document.getElementById('line').value)
  document.getElementById('line').value = ''
})
window.program.start()
