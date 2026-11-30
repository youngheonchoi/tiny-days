const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('desktop', {
  authRequest: (operation, payload) => ipcRenderer.invoke('auth:request', operation, payload),
  getFarmName: () => ipcRenderer.invoke('farm:name'),
  quitApp: () => ipcRenderer.invoke('app:quit'),
  beginFarmAdjust: (mode) => ipcRenderer.invoke('farm:adjust-begin', mode),
  endFarmAdjust: () => ipcRenderer.invoke('farm:adjust-end'),
  nudgeFarm: (mode, delta) => ipcRenderer.invoke('farm:nudge', mode, delta),
  openFarm: () => ipcRenderer.invoke('farm:open'),
  hideFarm: () => ipcRenderer.invoke('farm:hide'),
  openDashboard: () => ipcRenderer.invoke('dashboard:open'),
  setClickThrough: (ignore) => ipcRenderer.send('farm:click-through', Boolean(ignore)),
});
