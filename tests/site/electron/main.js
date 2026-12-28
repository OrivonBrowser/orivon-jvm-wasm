const { app, BrowserWindow, ipcMain } = require('electron')
const { spawn } = require('child_process')
const path = require('path')

// An app that ships a jar beside its code and looks for `java` as on any computer.
app.whenReady().then(() => {
  const window = new BrowserWindow({ webPreferences: { preload: path.join(__dirname, 'preload.js') } })
  let java
  ipcMain.on('start', () => {
    java = spawn('java', ['-jar', path.join(__dirname, 'site.jar'), 'talk'])
    for (const stream of [java.stdout, java.stderr]) stream.on('data', (data) => window.webContents.send('said', String(data)))
    java.on('error', (error) => window.webContents.send('said', `error: ${error.message}\n`))
    java.on('close', (code) => window.webContents.send('said', `ended with ${code}\n`))
  })
  ipcMain.on('line', (event, text) => java.stdin.write(`${text}\n`))
  window.loadFile('index.html')
})
