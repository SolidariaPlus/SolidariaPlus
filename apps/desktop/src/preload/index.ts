import { contextBridge, ipcRenderer } from "electron";
import type { AuthClaims, SignOutScope } from "@solidariaplus/auth";
import type { AuthConfigResponse, SessionResponse } from "@shared/ipc-types";

const authApi = {
  getConfig: (): Promise<AuthConfigResponse> => ipcRenderer.invoke("auth:getConfig"),
  getSession: (): Promise<SessionResponse | null> => ipcRenderer.invoke("auth:getSession"),
  signIn: (): Promise<void> => ipcRenderer.invoke("auth:signIn"),
  signOut: (scope?: SignOutScope): Promise<void> => ipcRenderer.invoke("auth:signOut", scope),
  onAuthStateChange: (listener: (claims: AuthClaims | undefined) => void): (() => void) => {
    const handler = (_event: Electron.IpcRendererEvent, claims: AuthClaims | undefined) => {
      listener(claims);
    };
    ipcRenderer.on("auth:state-changed", handler);
    return () => ipcRenderer.off("auth:state-changed", handler);
  },
  getAccessToken: (): Promise<string> => ipcRenderer.invoke("auth:getAccessToken"),
  getClaims: (): Promise<AuthClaims | undefined> => ipcRenderer.invoke("auth:getClaims"),
  isAuthenticated: (): Promise<boolean> => ipcRenderer.invoke("auth:isAuthenticated"),
};

const windowApi = {
  minimize: (): Promise<void> => ipcRenderer.invoke("window:minimize"),
  maximize: (): Promise<void> => ipcRenderer.invoke("window:maximize"),
  close: (): Promise<void> => ipcRenderer.invoke("window:close"),
  isMaximized: (): Promise<boolean> => ipcRenderer.invoke("window:isMaximized"),
};

const appApi = {
  getVersion: (): Promise<string> => ipcRenderer.invoke("app:getVersion"),
  quit: (): Promise<void> => ipcRenderer.invoke("app:quit"),
};

console.log("[preload] Starting preload script");
console.log("[preload] process.platform:", process.platform);
console.log("[preload] contextBridge available:", typeof contextBridge !== "undefined");
console.log("[preload] ipcRenderer available:", typeof ipcRenderer !== "undefined");

try {
  console.log("[preload] Exposing solidaria API");

  contextBridge.exposeInMainWorld("solidaria", {
    platform: process.platform,
    auth: authApi,
    window: windowApi,
    app: appApi,
  });

  console.log("[preload] solidaria API exposed successfully");
} catch (error) {
  console.error("[preload] Error exposing API:", error);
}
