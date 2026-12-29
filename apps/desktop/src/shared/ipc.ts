// Contract between the main process and the renderer. Tokens never cross it: the renderer only
// sees the claims and asks the main process to call the APIs on its behalf.
import type { AuthClaims, AuthRuntimeConfig, SignOutScope } from "@solidariaplus/auth";

export const IPC = {
  config: "app:config",
  restoreSession: "auth:restore-session",
  signIn: "auth:sign-in",
  signOut: "auth:sign-out",
  sessionChanged: "auth:session-changed",
  apiRequest: "api:request",
} as const;

/** Raised when the user closes the sign-in window; the sign-in screen does not treat it as a failure. */
export const SIGN_IN_CANCELLED = "sign_in_cancelled";

interface IpcFailure {
  readonly code: string;
  readonly message: string;
  readonly status?: number | undefined;
}

/** Custom error properties do not survive ipcRenderer.invoke, so failures travel as data. */
export type IpcResult<T> =
  { readonly ok: true; readonly value: T } | { readonly ok: false; readonly error: IpcFailure };

export interface ApiRequest {
  readonly url: string;
  readonly method: string;
  readonly headers: Readonly<Record<string, string>>;
  readonly body?: string | undefined;
}

export interface ApiResponse {
  readonly status: number;
  readonly statusText: string;
  readonly headers: ReadonlyArray<readonly [string, string]>;
  readonly body: string;
}

export interface DesktopConfig extends AuthRuntimeConfig {
  /** Base of the MS-03, MS-04 and MS-08 APIs, which may live on another gateway. */
  readonly savingsApiEndpoint: string;
}

export interface DesktopBridge {
  getConfig(): Promise<DesktopConfig>;
  restoreSession(): Promise<IpcResult<AuthClaims | undefined>>;
  signIn(): Promise<IpcResult<AuthClaims>>;
  signOut(scope: SignOutScope): Promise<IpcResult<void>>;
  onSessionChanged(listener: (claims: AuthClaims | undefined) => void): () => void;
  apiRequest(request: ApiRequest): Promise<IpcResult<ApiResponse>>;
}
