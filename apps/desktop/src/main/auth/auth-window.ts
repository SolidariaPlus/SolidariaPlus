import { AuthError } from "@solidariaplus/auth";
import { SIGN_IN_CANCELLED } from "@shared/ipc";
import { app, BrowserWindow, session } from "electron";
import { isAllowedNavigation, isRedirect } from "./auth-navigation.js";

// No "persist:" prefix: cookies of the authorization server live in memory only.
const PARTITION = "solidaria-sign-in";
// Chromium reports these for navigations that we cancel on purpose.
const IGNORED_LOAD_ERRORS = new Set([-3, -20]);

export interface AuthWindowOptions {
  readonly issuer: string;
  readonly redirectUri: string;
  readonly parent: () => BrowserWindow | undefined;
}

/**
 * Shows the sign-in pages of MS-17 inside the application and resolves with the redirect that
 * carries the authorization code. The window has no preload and no Node access, so the application
 * code cannot reach the page.
 */
export class AuthWindow {
  private window: BrowserWindow | undefined;

  constructor(private readonly options: AuthWindowOptions) {}

  focus(): void {
    this.window?.focus();
  }

  open(authorizationUrl: URL): Promise<URL> {
    const { issuer, redirectUri } = this.options;
    const authSession = session.fromPartition(PARTITION);
    authSession.setPermissionRequestHandler((_contents, _permission, decide) => decide(false));

    const parent = this.options.parent();
    const window = new BrowserWindow({
      width: 520,
      height: 760,
      ...(parent ? { parent, modal: true } : {}),
      autoHideMenuBar: true,
      show: false,
      title: `Inicio de sesión seguro · ${authorizationUrl.host}`,
      webPreferences: {
        session: authSession,
        sandbox: true,
        contextIsolation: true,
        nodeIntegration: false,
        devTools: !app.isPackaged,
      },
    });
    this.window = window;
    window.removeMenu();

    return new Promise<URL>((resolve, reject) => {
      let settled = false;
      const settle = (outcome: () => void) => {
        if (settled) return;
        settled = true;
        outcome();
        authSession.webRequest.onBeforeRequest(null);
        this.window = undefined;
        if (!window.isDestroyed()) window.destroy();
        void authSession.clearStorageData();
      };

      authSession.webRequest.onBeforeRequest((details, respond) => {
        if (!isRedirect(details.url, redirectUri)) return respond({});
        respond({ cancel: true });
        settle(() => resolve(new URL(details.url)));
      });

      const restrict = (event: { preventDefault(): void; url: string }) => {
        if (isRedirect(event.url, redirectUri)) return;
        if (!isAllowedNavigation(event.url, issuer)) event.preventDefault();
      };
      window.webContents.on("will-navigate", restrict);
      window.webContents.on("will-redirect", restrict);
      window.webContents.setWindowOpenHandler(() => ({ action: "deny" }));
      // The title keeps showing which server receives the password.
      window.on("page-title-updated", (event) => event.preventDefault());

      window.webContents.on("did-fail-load", (_event, errorCode, description, _url, mainFrame) => {
        if (!mainFrame || IGNORED_LOAD_ERRORS.has(errorCode)) return;
        settle(() => reject(new AuthError("network_error", description)));
      });
      window.on("closed", () =>
        settle(() => reject(new AuthError(SIGN_IN_CANCELLED, "The sign-in window was closed"))),
      );

      window.once("ready-to-show", () => window.show());
      // Failures are reported by did-fail-load.
      window.loadURL(authorizationUrl.toString()).catch(() => undefined);
    });
  }
}
