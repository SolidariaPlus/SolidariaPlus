import { join } from "node:path";
import { BrowserWindow, type BrowserWindowConstructorOptions, screen } from "electron";

export interface WindowManagerOptions {
  readonly preloadPath: string;
  readonly rendererUrl?: string;
}

export class WindowManager {
  private mainWindow: BrowserWindow | undefined;
  private readonly options: WindowManagerOptions;

  constructor(options: WindowManagerOptions) {
    this.options = options;
  }

  createMainWindow(): BrowserWindow {
    const primaryDisplay = screen.getPrimaryDisplay();
    const { width, height } = primaryDisplay.workAreaSize;

    const windowOptions: BrowserWindowConstructorOptions = {
      width: Math.min(1200, width * 0.9),
      height: Math.min(800, height * 0.9),
      minWidth: 800,
      minHeight: 600,
      show: false,
      titleBarStyle: "hidden",
      titleBarOverlay: {
        color: "#ffffff",
        symbolColor: "#1a1a2e",
        height: 36,
      },
      webPreferences: {
        preload: this.options.preloadPath,
        contextIsolation: true,
        sandbox: true,
        nodeIntegration: false,
        webSecurity: true,
        allowRunningInsecureContent: false,
        experimentalFeatures: false,
      },
    };

    this.mainWindow = new BrowserWindow(windowOptions);

    this.mainWindow.once("ready-to-show", () => {
      this.mainWindow?.show();
    });

    this.mainWindow.on("closed", () => {
      this.mainWindow = undefined;
    });

    if (this.options.rendererUrl) {
      this.mainWindow.loadURL(this.options.rendererUrl);
    } else {
      this.mainWindow.loadFile(join(__dirname, "../../renderer/index.html"));
    }

    return this.mainWindow;
  }

  getMainWindow(): BrowserWindow | undefined {
    return this.mainWindow;
  }

  destroyMainWindow(): void {
    if (this.mainWindow) {
      this.mainWindow.destroy();
      this.mainWindow = undefined;
    }
  }

  setupWindowControls(): void {
    if (!this.mainWindow) return;

    const { webContents } = this.mainWindow;

    webContents.setWindowOpenHandler(({ url }) => {
      if (url.startsWith("http:") || url.startsWith("https:")) {
        require("electron").shell.openExternal(url);
      }
      return { action: "deny" };
    });
  }
}

export function createWindowManager(options: WindowManagerOptions): WindowManager {
  return new WindowManager(options);
}
