const { contextBridge, ipcRenderer } = require("electron");

contextBridge.exposeInMainWorld("telemax", {
  switchService: (service) => ipcRenderer.invoke("telemax:switch-service", service),
  reloadService: (service) => ipcRenderer.invoke("telemax:reload-service", service),
  clearServiceSession: (service) => ipcRenderer.invoke("telemax:clear-service-session", service),
  onActiveServiceChanged: (callback) => {
    const listener = (_event, service) => callback(service);
    ipcRenderer.on("active-service-changed", listener);
    return () => ipcRenderer.removeListener("active-service-changed", listener);
  },
  onServiceCrashed: (callback) => {
    const listener = (_event, details) => callback(details);
    ipcRenderer.on("service-crashed", listener);
    return () => ipcRenderer.removeListener("service-crashed", listener);
  }
});
