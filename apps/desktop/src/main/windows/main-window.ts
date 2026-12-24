import { join } from "node:path";
import { app, BrowserWindow, screen, shell } from "electron";
import { isVisibleOn, readWindowState, writeWindowState } from "./window-state.js";

export function createMainWindow(): BrowserWindow {
  const { width, height } = screen.getPrimaryDisplay().workAreaSize;
  const stateFile = join(app.getPath("userData"), "window-state.json");
  const saved = readWindowState(stateFile);
  const areas = screen.getAllDisplays().map((display) => display.workArea);
  const restored = saved && isVisibleOn(saved.bounds, areas) ? saved.bounds : undefined;
  const window = new BrowserWindow({
    width: Math.min(1200, Math.round(width * 0.9)),
    height: Math.min(800, Math.round(height * 0.9)),
    ...restored,
    minWidth: 800,
    minHeight: 600,
    show: false,
    autoHideMenuBar: true,
    webPreferences: {
      preload: join(__dirname, "../preload/index.js"),
      contextIsolation: true,
      sandbox: true,
      nodeIntegration: false,
      devTools: !app.isPackaged,
    },
  });
  window.once("ready-to-show", () => {
    if (saved?.maximized) window.maximize();
    window.show();
  });
  window.on("close", () => {
    writeWindowState(stateFile, {
      bounds: window.getNormalBounds(),
      maximized: window.isMaximized(),
    });
  });

  // Routes live in the URL hash, so the window never needs to leave its own document.
  const devServer = app.isPackaged ? undefined : process.env["ELECTRON_RENDERER_URL"];
  window.webContents.on("will-navigate", (event) => {
    if (!devServer || !event.url.startsWith(devServer)) event.preventDefault();
  });
  // Certificate downloads open in the system browser.
  window.webContents.setWindowOpenHandler(({ url }) => {
    if (url.startsWith("https:") || (!app.isPackaged && url.startsWith("http:"))) {
      void shell.openExternal(url);
    }
    return { action: "deny" };
  });

  if (devServer) void window.loadURL(devServer);
  else void window.loadFile(join(__dirname, "../renderer/index.html"));
  return window;
}
