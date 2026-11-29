import { ipcMain, BrowserWindow } from "electron";
import {
  createAuthClient,
  createAuthorizationRequest,
  type AuthClient,
  type AuthRuntimeConfig,
  type AuthClaims,
  type SignOutScope,
  type AuthStateListener,
} from "@solidariaplus/auth";
import { LoopbackServer, createLoopbackServer } from "./loopback-server.js";
import { ElectronPlatformAdapter } from "./electron-platform-adapter.js";
import { createSafeStorageVault } from "./safe-storage-vault.js";

export interface MainAuthClientEvents {
  onAuthStateChange: (claims: AuthClaims | undefined) => void;
  onSignInStarted: () => void;
  onSignInCompleted: (claims: AuthClaims) => void;
  onSignInFailed: (error: Error) => void;
  onSignOutCompleted: (scope: SignOutScope) => void;
  onError: (error: Error) => void;
}

export class MainAuthClient {
  private authClient: AuthClient | undefined;
  private platformAdapter: ElectronPlatformAdapter | undefined;
  private loopbackServer: LoopbackServer | undefined;
  private config: AuthRuntimeConfig | undefined;
  private mainWindow: BrowserWindow | undefined;
  private events: Partial<MainAuthClientEvents> = {};
  private isSigningIn = false;

  setMainWindow(window: BrowserWindow): void {
    this.mainWindow = window;
  }

  setEvents(events: Partial<MainAuthClientEvents>): void {
    this.events = events;
  }

  async initialize(config: AuthRuntimeConfig): Promise<void> {
    this.config = config;
    const vault = createSafeStorageVault();
    this.platformAdapter = new ElectronPlatformAdapter(config.redirectUri, vault);

    this.authClient = createAuthClient(config, this.platformAdapter, {
      onSignInRequired: (error) => {
        this.notifyAuthStateChange(undefined);
        this.events.onError?.(error);
      },
    });

    this.authClient.subscribe((claims) => {
      this.notifyAuthStateChange(claims);
    });

    await this.restoreSession();
    this.setupIpcHandlers();
  }

  private setupIpcHandlers(): void {
    ipcMain.handle("auth:getConfig", () => this.config);
    ipcMain.handle("auth:getSession", async () => {
      if (!this.authClient) return null;
      try {
        const accessToken = await this.authClient.getAccessToken();
        const claims = this.authClient.getClaims();
        return { accessToken, claims };
      } catch {
        return null;
      }
    });
    ipcMain.handle("auth:signIn", async () => this.startSignIn());
    ipcMain.handle("auth:signOut", async (_event, scope: SignOutScope = "current") => {
      return this.signOut(scope);
    });
    ipcMain.handle("auth:subscribe", (_event, _callbackId: string) => {
      return true;
    });

    ipcMain.handle("auth:getAccessToken", async () => this.getAccessToken());
    ipcMain.handle("auth:getClaims", async () => this.getClaims());
    ipcMain.handle("auth:isAuthenticated", async () => this.isAuthenticated());
  }

  private async restoreSession(): Promise<void> {
    if (!this.authClient) return;
    try {
      const claims = await this.authClient.restoreSession();
      this.notifyAuthStateChange(claims);
    } catch (error) {
      console.error("[main-auth] Session restoration failed:", error);
      this.notifyAuthStateChange(undefined);
    }
  }

  async startSignIn(): Promise<void> {
    if (this.isSigningIn || !this.authClient || !this.platformAdapter || !this.config) {
      throw new Error("Auth client not initialized or sign-in already in progress");
    }

    this.isSigningIn = true;
    this.events.onSignInStarted?.();

    try {
      const { platform, crypto } = (this.authClient as any).deps;
      const redirectUri = platform.prepareRedirectUri
        ? await platform.prepareRedirectUri(this.config.redirectUri)
        : this.config.redirectUri;
      const request = await createAuthorizationRequest(this.config, { redirectUri }, crypto);
      await platform.transactionStore.save(request.transaction);

      this.loopbackServer = createLoopbackServer(
        request.transaction,
        this.config.endpoints.token,
        this.config.clientId,
        redirectUri,
      );

      const port = await this.loopbackServer.start();
      platform.setLoopbackPort(port);

      const authUrl = new URL(this.config.endpoints.authorization);
      authUrl.searchParams.set("redirect_uri", this.loopbackServer.getRedirectUri());

      await platform.openAuthorization(authUrl);

      const tokens = await this.loopbackServer.waitForCallback();
      this.loopbackServer = undefined;

      if (tokens.refreshToken) {
        await platform.refreshTokenVault.write(tokens.refreshToken);
      }

      const sessionManager = (this.authClient as any).deps?.session;
      if (sessionManager) {
        sessionManager.accept({
          accessToken: tokens.accessToken,
          refreshToken: tokens.refreshToken,
          idToken: tokens.idToken,
          expiresAt: Date.now() + tokens.expiresIn * 1000,
          tokenType: tokens.tokenType,
          scope: tokens.scope,
        });
      }

      const claims = (this.authClient as any).claimsOf(tokens.accessToken);
      this.isSigningIn = false;
      this.events.onSignInCompleted?.(claims);
      this.notifyAuthStateChange(claims);
    } catch (error) {
      this.isSigningIn = false;
      this.events.onSignInFailed?.(error instanceof Error ? error : new Error(String(error)));
      throw error;
    }
  }

  async signOut(scope: SignOutScope = "current"): Promise<void> {
    if (!this.authClient) return;

    try {
      await this.authClient.signOut(scope);
      this.events.onSignOutCompleted?.(scope);
    } catch (error) {
      this.events.onError?.(error instanceof Error ? error : new Error(String(error)));
      throw error;
    }
  }

  async getAccessToken(): Promise<string | undefined> {
    if (!this.authClient) return undefined;
    try {
      return await this.authClient.getAccessToken();
    } catch {
      return undefined;
    }
  }

  getClaims(): AuthClaims | undefined {
    return this.authClient?.getClaims();
  }

  isAuthenticated(): boolean {
    return this.authClient?.isAuthenticated() ?? false;
  }

  subscribe(listener: AuthStateListener): () => void {
    if (!this.authClient) return () => {};
    return this.authClient.subscribe(listener);
  }

  private notifyAuthStateChange(claims: AuthClaims | undefined): void {
    this.events.onAuthStateChange?.(claims);
    this.mainWindow?.webContents.send("auth:state-changed", claims);
  }

  getConfig(): AuthRuntimeConfig | undefined {
    return this.config;
  }

  destroy(): void {
    ipcMain.removeHandler("auth:getConfig");
    ipcMain.removeHandler("auth:getSession");
    ipcMain.removeHandler("auth:signIn");
    ipcMain.removeHandler("auth:signOut");
    ipcMain.removeHandler("auth:subscribe");
    ipcMain.removeAllListeners("auth:getClaims");
    ipcMain.removeAllListeners("auth:isAuthenticated");
  }
}

let mainAuthClientInstance: MainAuthClient | undefined;

export function getMainAuthClient(): MainAuthClient {
  if (!mainAuthClientInstance) {
    mainAuthClientInstance = new MainAuthClient();
  }
  return mainAuthClientInstance;
}

export function createMainAuthClient(): MainAuthClient {
  mainAuthClientInstance = new MainAuthClient();
  return mainAuthClientInstance;
}
