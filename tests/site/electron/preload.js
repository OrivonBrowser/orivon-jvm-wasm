const { contextBridge, ipcRenderer } = require('electron')

contextBridge.exposeInMainWorld('program', {
  start: () => ipcRenderer.send('start'),
  line: (text) => ipcRenderer.send('line', text),
  heard: (listen) => ipcRenderer.on('said', (event, text) => listen(text))
})
