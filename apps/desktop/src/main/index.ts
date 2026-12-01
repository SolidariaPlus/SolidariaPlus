import { join } from "node:path";
import { app, BrowserWindow, ipcMain } from "electron";
import { createWindowManager } from "./windows/window-manager.js";
import { loadMainRuntimeConfig } from "./config/runtime-config.js";
import { getMainAuthClient } from "./auth/main-auth-client.js";
import { IPC_CHANNELS } from "./ipc/channels.js";

const preloadPath = join(__dirname, "../preload/index.js");

let mainWindow: BrowserWindow | undefined;
const windowManager = createWindowManager({
  preloadPath,
  rendererUrl: process.env["ELECTRON_RENDERER_URL"],
});
const authClient = getMainAuthClient();

async function initializeApp(): Promise<void> {
  try {
    const config = await loadMainRuntimeConfig();
    await authClient.initialize(config);
    authClient.setMainWindow(mainWindow!);
    authClient.setEvents({
      onAuthStateChange: (claims) => {
        mainWindow?.webContents.send(IPC_CHANNELS.AUTH.STATE_CHANGED, claims);
      },
      onSignInStarted: () => {
        mainWindow?.webContents.send("auth:sign-in-started");
      },
      onSignInCompleted: (claims) => {
        mainWindow?.webContents.send("auth:sign-in-completed", claims);
      },
      onSignInFailed: (error) => {
        mainWindow?.webContents.send("auth:sign-in-failed", error.message);
      },
      onSignOutCompleted: (scope) => {
        mainWindow?.webContents.send("auth:sign-out-completed", scope);
      },
      onError: (error) => {
        mainWindow?.webContents.send("auth:error", error.message);
      },
    });
  } catch (error) {
    console.error("[main] Failed to initialize app:", error);
    app.quit();
  }
}

function createMainWindow(): void {
  mainWindow = windowManager.createMainWindow();
  windowManager.setupWindowControls();

  mainWindow.on("closed", () => {
    mainWindow = undefined;
  });
}

function setupWindowIpcHandlers(): void {
  ipcMain.handle(IPC_CHANNELS.WINDOW.MINIMIZE, () => {
    mainWindow?.minimize();
  });

  ipcMain.handle(IPC_CHANNELS.WINDOW.MAXIMIZE, () => {
    if (mainWindow?.isMaximized()) {
      mainWindow.unmaximize();
    } else {
      mainWindow?.maximize();
    }
  });

  ipcMain.handle(IPC_CHANNELS.WINDOW.CLOSE, () => {
    mainWindow?.close();
  });

  ipcMain.handle(IPC_CHANNELS.WINDOW.IS_MAXIMIZED, () => {
    return mainWindow?.isMaximized() ?? false;
  });
}

function setupAppIpcHandlers(): void {
  ipcMain.handle(IPC_CHANNELS.APP.GET_VERSION, () => app.getVersion());
  ipcMain.handle(IPC_CHANNELS.APP.QUIT, () => app.quit());
}

app.whenReady().then(async () => {
  await initializeApp();
  createMainWindow();
  setupWindowIpcHandlers();
  setupAppIpcHandlers();

  app.on("activate", () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      createMainWindow();
      setupWindowIpcHandlers();
    }
  });
});

app.on("window-all-closed", () => {
  authClient.destroy();
  if (process.platform !== "darwin") app.quit();
});
