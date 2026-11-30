const { app, BrowserWindow, WebContentsView, ipcMain, shell } = require("electron");
const path = require("node:path");

const SERVICES = {
  telegram: {
    label: "Telegram",
    url: "https://web.telegram.org/",
    partition: "persist:telemax-telegram"
  },
  max: {
    label: "MAX",
    url: "https://web.max.ru/",
    partition: "persist:telemax-max"
  }
};

let windowRef;
let serviceViews = {};
let activeService = "telegram";

function isWebUrl(value) {
  try {
    const url = new URL(value);
    return url.protocol === "https:" || url.protocol === "http:";
  } catch {
    return false;
  }
}

function createServiceView(key) {
  const service = SERVICES[key];
  const view = new WebContentsView({
    webPreferences: {
      partition: service.partition,
      preload: path.join(__dirname, "preload.cjs"),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true
    }
  });

  view.webContents.setWindowOpenHandler(({ url }) => {
    if (isWebUrl(url)) shell.openExternal(url);
    return { action: "deny" };
  });

  view.webContents.on("will-navigate", (event, url) => {
    if (!isWebUrl(url)) event.preventDefault();
  });

  view.webContents.on("will-redirect", (event, url) => {
    if (!isWebUrl(url)) event.preventDefault();
  });

  view.webContents.on("render-process-gone", (_event, details) => {
    if (windowRef && !windowRef.isDestroyed()) {
      windowRef.webContents.send("service-crashed", { service: key, reason: details.reason });
    }
  });

  view.webContents.loadURL(service.url);
  return view;
}

function layoutViews() {
  if (!windowRef || windowRef.isDestroyed()) return;
  const [width, height] = windowRef.getContentSize();
  const topBarHeight = 68;
  for (const [key, view] of Object.entries(serviceViews)) {
    view.setBounds({
      x: 0,
      y: topBarHeight,
      width,
      height: Math.max(0, height - topBarHeight)
    });
    view.setVisible(key === activeService);
  }
}

function activateService(key) {
  if (!SERVICES[key] || !serviceViews[key]) return;
  activeService = key;
  layoutViews();
  if (windowRef && !windowRef.isDestroyed()) {
    windowRef.webContents.send("active-service-changed", key);
  }
}

function createWindow() {
  windowRef = new BrowserWindow({
    width: 1280,
    height: 820,
    minWidth: 760,
    minHeight: 540,
    backgroundColor: "#101722",
    title: "Telemax",
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, "preload.cjs"),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true
    }
  });

  windowRef.loadFile(path.join(__dirname, "ui", "index.html"));

  for (const key of Object.keys(SERVICES)) {
    serviceViews[key] = createServiceView(key);
    windowRef.contentView.addChildView(serviceViews[key]);
  }

  windowRef.webContents.on("did-finish-load", () => {
    layoutViews();
    windowRef.webContents.send("active-service-changed", activeService);
  });

  windowRef.on("resize", layoutViews);
  windowRef.on("closed", () => {
    serviceViews = {};
    windowRef = null;
  });
}

ipcMain.handle("telemax:switch-service", (_event, key) => {
  activateService(key);
  return activeService;
});

ipcMain.handle("telemax:reload-service", (_event, key) => {
  const view = serviceViews[key];
  if (view) view.webContents.reload();
});

ipcMain.handle("telemax:clear-service-session", async (_event, key) => {
  if (!SERVICES[key] || !serviceViews[key]) return false;
  const view = serviceViews[key];
  await view.webContents.session.clearStorageData();
  view.webContents.reload();
  return true;
});

app.whenReady().then(createWindow);

app.on("activate", () => {
  if (BrowserWindow.getAllWindows().length === 0) createWindow();
});

app.on("window-all-closed", () => {
  if (process.platform !== "darwin") app.quit();
});
