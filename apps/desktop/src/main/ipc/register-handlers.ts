import type { AuthRuntimeConfig, SignOutScope } from "@solidariaplus/auth";
import { IPC, type ApiRequest, type ApiResponse } from "@shared/ipc";
import { ipcMain, type BrowserWindow, type IpcMainInvokeEvent } from "electron";
import type { SessionService } from "../auth/session-service.js";
import { toResult } from "./to-result.js";

export interface HandlerDependencies {
  readonly config: AuthRuntimeConfig;
  readonly sessions: SessionService;
  readonly forward: (request: ApiRequest) => Promise<ApiResponse>;
  readonly mainWindow: () => BrowserWindow | undefined;
}

export function registerHandlers({ config, sessions, forward, mainWindow }: HandlerDependencies) {
  // Only the top frame of the application window may use the bridge.
  const handle = <A extends unknown[]>(channel: string, listener: (...args: A) => unknown) => {
    ipcMain.handle(channel, (event: IpcMainInvokeEvent, ...args: unknown[]) => {
      const contents = mainWindow()?.webContents;
      if (!contents || event.sender !== contents || event.senderFrame !== contents.mainFrame) {
        throw new Error(`Rejected ${channel} from an unknown sender`);
      }
      return listener(...(args as A));
    });
  };

  handle(IPC.config, () => config);
  handle(IPC.restoreSession, () => toResult(() => sessions.restoreSession()));
  handle(IPC.signIn, () => toResult(() => sessions.signIn()));
  handle(IPC.signOut, (scope: SignOutScope) =>
    toResult(() => sessions.signOut(scope === "all" ? "all" : "current")),
  );
  handle(IPC.apiRequest, (request: ApiRequest) => toResult(() => forward(request)));
}
