import type { AuthClaims, SignOutScope } from "@solidariaplus/auth";
import {
  createContext,
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  useSyncExternalStore,
  type ReactNode,
} from "react";
import type { ElectronAuthAPI } from "@shared/ipc-types";

export type AuthStatus = "restoring" | "authenticated" | "anonymous";

export type SessionEnd = "signed-out" | "expired";

export interface AuthContextValue {
  readonly status: AuthStatus;
  readonly claims: AuthClaims | undefined;
  readonly sessionEnd: SessionEnd | undefined;
  readonly activationUrl: string;
  signIn(): Promise<void>;
  completeSignIn(): Promise<AuthClaims>;
  signOut(scope?: SignOutScope): Promise<void>;
}

export const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export interface ElectronAuthProviderProps {
  readonly children: ReactNode;
}

function getSolidariaAuth(): ElectronAuthAPI {
  if (typeof window === "undefined" || !window.solidaria?.auth) {
    throw new Error("Electron auth API not available. Are you running in the Electron renderer?");
  }
  return window.solidaria.auth;
}

function createClaimsStore(authApi: ElectronAuthAPI) {
  let currentClaims: AuthClaims | undefined;
  const listeners = new Set<() => void>();

  const unsubscribe = authApi.onAuthStateChange((claims) => {
    currentClaims = claims;
    listeners.forEach((listener) => listener());
  });

  return {
    subscribe: (listener: () => void) => {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
        if (listeners.size === 0) {
          unsubscribe();
        }
      };
    },
    getSnapshot: () => currentClaims,
    getServerSnapshot: () => undefined,
  };
}

export function ElectronAuthProvider({ children }: ElectronAuthProviderProps) {
  const authApi = getSolidariaAuth();
  const claimsStore = useMemo(() => createClaimsStore(authApi), [authApi]);

  const subscribe = useCallback(
    (onChange: () => void) => claimsStore.subscribe(onChange),
    [claimsStore],
  );
  const claims = useSyncExternalStore(
    subscribe,
    claimsStore.getSnapshot,
    claimsStore.getServerSnapshot,
  );
  const [restoring, setRestoring] = useState(true);
  const [sessionEnd, setSessionEnd] = useState<SessionEnd>();
  const [config, setConfig] = useState<{ endpoints: { activation: string } } | null>(null);
  const signingOut = useRef(false);

  useEffect(() => {
    let wasAuthenticated = false;
    const unsub = authApi.onAuthStateChange((next) => {
      if (wasAuthenticated && !next) {
        setSessionEnd(signingOut.current ? "signed-out" : "expired");
      }
      if (next) setSessionEnd(undefined);
      wasAuthenticated = next !== undefined;
    });
    return unsub;
  }, [authApi]);

  useEffect(() => {
    let active = true;
    authApi
      .getSession()
      .then((session) => {
        if (active && session?.claims) {
          // Session restored
        }
      })
      .catch(() => undefined)
      .finally(() => {
        if (active) setRestoring(false);
      });
    return () => {
      active = false;
    };
  }, [authApi]);

  useEffect(() => {
    let active = true;
    authApi.getConfig().then((cfg) => {
      if (active) setConfig(cfg);
    });
    return () => {
      active = false;
    };
  }, [authApi]);

  const signIn = useCallback(() => authApi.signIn(), [authApi]);

  const completeSignIn = useCallback(async () => {
    const result = await authApi.getSession();
    return result?.claims as AuthClaims;
  }, [authApi]);

  const signOut = useCallback(
    async (scope?: SignOutScope) => {
      signingOut.current = true;
      try {
        await authApi.signOut(scope);
      } finally {
        signingOut.current = false;
      }
    },
    [authApi],
  );

  const value = useMemo<AuthContextValue>(
    () => ({
      status: claims ? "authenticated" : restoring ? "restoring" : "anonymous",
      claims,
      sessionEnd,
      activationUrl: config?.endpoints?.activation ?? "",
      signIn,
      completeSignIn,
      signOut,
    }),
    [claims, restoring, sessionEnd, config, signIn, completeSignIn, signOut],
  );

  return <AuthContext value={value}>{children}</AuthContext>;
}

export function useAuth(): AuthContextValue {
  const context = React.useContext(AuthContext);
  if (!context) throw new Error("useAuth must be used within an ElectronAuthProvider");
  return context;
}

import React from "react";
