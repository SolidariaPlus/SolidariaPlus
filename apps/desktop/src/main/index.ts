import { createAuthClient } from "@solidariaplus/auth";
import { IPC } from "@shared/ipc";
import { app, type BrowserWindow } from "electron";
import { createApiForwarder } from "./api/api-forwarder.js";
import { AuthWindow } from "./auth/auth-window.js";
import { ElectronPlatformAdapter } from "./auth/electron-platform-adapter.js";
import { SafeStorageRefreshTokenVault } from "./auth/safe-storage-vault.js";
import { SessionService } from "./auth/session-service.js";
import { desktopAppId, loadDesktopConfig } from "./config/desktop-config.js";
import { registerHandlers } from "./ipc/register-handlers.js";
import { createMainWindow } from "./windows/main-window.js";

let mainWindow: BrowserWindow | undefined;

function start(): void {
  const config = loadDesktopConfig();
  const authWindow = new AuthWindow({
    issuer: config.issuer,
    redirectUri: config.redirectUri,
    parent: () => mainWindow,
  });
  const client = createAuthClient(
    config,
    new ElectronPlatformAdapter(authWindow, new SafeStorageRefreshTokenVault()),
  );
  client.subscribe((claims) => mainWindow?.webContents.send(IPC.sessionChanged, claims));

  registerHandlers({
    config,
    sessions: new SessionService(client, () => authWindow.focus()),
    forward: createApiForwarder(config, client.fetch),
    mainWindow: () => mainWindow,
  });

  mainWindow = createMainWindow();
  mainWindow.on("closed", () => {
    mainWindow = undefined;
  });
}

// One instance only: two would rotate the same refresh token and MS-17 would revoke the session.
if (app.requestSingleInstanceLock()) {
  app.setAppUserModelId(desktopAppId());
  app.on("second-instance", () => {
    if (mainWindow?.isMinimized()) mainWindow.restore();
    mainWindow?.focus();
  });
  app.on("window-all-closed", () => app.quit());
  app.whenReady().then(start, (error: unknown) => {
    console.error("[main] Failed to start:", error);
    app.quit();
  });
} else {
  app.quit();
}
