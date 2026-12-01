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

function getSolidariaAuth(): ElectronAuthAPI | null {
  if (typeof window === "undefined" || !window.solidaria?.auth) {
    return null;
  }
  return window.solidaria.auth;
}

function createClaimsStore(authApi: ElectronAuthAPI) {
  let currentClaims: AuthClaims | undefined;
  const listeners = new Set<() => void>();
  let unsubscribe: (() => void) | undefined;

  return {
    subscribe: (listener: () => void) => {
      listeners.add(listener);
      if (!unsubscribe) {
        unsubscribe = authApi.onAuthStateChange((claims) => {
          currentClaims = claims;
          listeners.forEach((notify) => notify());
        });
      }
      return () => {
        listeners.delete(listener);
        if (listeners.size === 0 && unsubscribe) {
          unsubscribe();
          unsubscribe = undefined;
        }
      };
    },
    setSnapshot: (claims: AuthClaims | undefined) => {
      currentClaims = claims;
      listeners.forEach((listener) => listener());
    },
    getSnapshot: () => currentClaims,
    getServerSnapshot: () => undefined,
  };
}

function ElectronAuthProviderInner({ children }: ElectronAuthProviderProps) {
  const authApi = getSolidariaAuth();
  const [apiReady, setApiReady] = useState(authApi !== null);

  useEffect(() => {
    if (apiReady) return;
    const checkApi = () => {
      const api = getSolidariaAuth();
      if (api) {
        setApiReady(true);
      } else {
        setTimeout(checkApi, 50);
      }
    };
    checkApi();
  }, [apiReady]);

  const claimsStore = useMemo(
    () => (apiReady ? createClaimsStore(getSolidariaAuth()!) : null),
    [apiReady],
  );

  const subscribe = useCallback(
    (onChange: () => void) => claimsStore?.subscribe(onChange) ?? (() => {}),
    [claimsStore],
  );
  const claims = useSyncExternalStore(
    subscribe,
    () => claimsStore?.getSnapshot() ?? undefined,
    () => undefined,
  );
  const [restoring, setRestoring] = useState(true);
  const [sessionEnd, setSessionEnd] = useState<SessionEnd>();
  const [config, setConfig] = useState<{ endpoints: { activation: string } } | null>(null);
  const signingOut = useRef(false);

  // Watches the store, not the IPC events: a restored session only reaches it through getSession.
  useEffect(() => {
    if (!claimsStore) return;
    let wasAuthenticated = claimsStore.getSnapshot() !== undefined;
    return claimsStore.subscribe(() => {
      const next = claimsStore.getSnapshot();
      if (wasAuthenticated && !next) {
        setSessionEnd(signingOut.current ? "signed-out" : "expired");
      }
      if (next) setSessionEnd(undefined);
      wasAuthenticated = next !== undefined;
    });
  }, [claimsStore]);

  useEffect(() => {
    if (!apiReady) return;
    const authApi = getSolidariaAuth()!;
    let active = true;
    authApi
      .getSession()
      .then((session) => {
        if (active && session?.claims) claimsStore?.setSnapshot(session.claims);
      })
      .catch(() => undefined)
      .finally(() => {
        if (active) setRestoring(false);
      });
    return () => {
      active = false;
    };
  }, [apiReady, claimsStore]);

  useEffect(() => {
    if (!apiReady) return;
    const authApi = getSolidariaAuth()!;
    let active = true;
    authApi.getConfig().then((cfg) => {
      if (active) setConfig(cfg);
    });
    return () => {
      active = false;
    };
  }, [apiReady]);

  const signIn = useCallback(() => getSolidariaAuth()?.signIn() ?? Promise.resolve(), []);
  const completeSignIn = useCallback(async () => {
    const authApi = getSolidariaAuth();
    if (!authApi) return undefined as unknown as AuthClaims;
    const result = await authApi.getSession();
    return result?.claims as AuthClaims;
  }, []);
  const signOut = useCallback(async (scope?: SignOutScope) => {
    signingOut.current = true;
    try {
      await getSolidariaAuth()?.signOut(scope);
    } finally {
      signingOut.current = false;
    }
  }, []);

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

export function ElectronAuthProvider({ children }: ElectronAuthProviderProps) {
  return <ElectronAuthProviderInner>{children}</ElectronAuthProviderInner>;
}

export function useAuth(): AuthContextValue {
  const context = React.useContext(AuthContext);
  if (!context) throw new Error("useAuth must be used within an ElectronAuthProvider");
  return context;
}

import React from "react";
