import type { AuthClaims } from "@solidariaplus/auth";
import { IPC, type DesktopBridge } from "@shared/ipc";
import { contextBridge, ipcRenderer, type IpcRendererEvent } from "electron";

const bridge: DesktopBridge = {
  getConfig: () => ipcRenderer.invoke(IPC.config),
  restoreSession: () => ipcRenderer.invoke(IPC.restoreSession),
  signIn: () => ipcRenderer.invoke(IPC.signIn),
  signOut: (scope) => ipcRenderer.invoke(IPC.signOut, scope),
  onSessionChanged: (listener) => {
    const handler = (_event: IpcRendererEvent, claims: AuthClaims | undefined) => listener(claims);
    ipcRenderer.on(IPC.sessionChanged, handler);
    return () => ipcRenderer.off(IPC.sessionChanged, handler);
  },
  apiRequest: (request) => ipcRenderer.invoke(IPC.apiRequest, request),
};

contextBridge.exposeInMainWorld("solidaria", bridge);
