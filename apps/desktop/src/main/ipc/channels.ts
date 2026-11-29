export const IPC_CHANNELS = {
  AUTH: {
    GET_CONFIG: "auth:getConfig",
    GET_SESSION: "auth:getSession",
    SIGN_IN: "auth:signIn",
    SIGN_OUT: "auth:signOut",
    SUBSCRIBE: "auth:subscribe",
    STATE_CHANGED: "auth:state-changed",
  },
  WINDOW: {
    MINIMIZE: "window:minimize",
    MAXIMIZE: "window:maximize",
    CLOSE: "window:close",
    IS_MAXIMIZED: "window:isMaximized",
  },
  APP: {
    GET_VERSION: "app:getVersion",
    QUIT: "app:quit",
  },
} as const;

export type IpcChannels = typeof IPC_CHANNELS;
