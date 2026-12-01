import type { AuthClaims, SignOutScope } from "@solidariaplus/auth";

export interface AuthConfigResponse {
  readonly issuer: string;
  readonly clientId: string;
  readonly redirectUri: string;
  readonly apiEndpoint: string;
  readonly scopes: readonly string[];
  readonly endpoints: {
    readonly authorization: string;
    readonly token: string;
    readonly sessions: string;
    readonly activation: string;
  };
}

export interface SessionResponse {
  readonly accessToken: string;
  readonly claims: AuthClaims | undefined;
}

export interface ElectronAuthAPI {
  readonly getConfig: () => Promise<AuthConfigResponse>;
  readonly getSession: () => Promise<SessionResponse | null>;
  readonly signIn: () => Promise<void>;
  readonly signOut: (scope?: SignOutScope) => Promise<void>;
  readonly onAuthStateChange: (listener: (claims: AuthClaims | undefined) => void) => () => void;
  readonly getAccessToken: () => Promise<string>;
  readonly getClaims: () => Promise<AuthClaims | undefined>;
  readonly isAuthenticated: () => Promise<boolean>;
}

export interface ElectronWindowAPI {
  readonly minimize: () => Promise<void>;
  readonly maximize: () => Promise<void>;
  readonly close: () => Promise<void>;
  readonly isMaximized: () => Promise<boolean>;
}

export interface ElectronAppAPI {
  readonly getVersion: () => Promise<string>;
  readonly quit: () => Promise<void>;
}

declare global {
  interface Window {
    readonly solidaria: {
      readonly auth: ElectronAuthAPI;
      readonly window: ElectronWindowAPI;
      readonly app: ElectronAppAPI;
      readonly platform: NodeJS.Platform;
    };
  }
}
