import {
  AuthError,
  type AuthClaims,
  type AuthClient,
  type AuthRuntimeConfig,
  type AuthStateListener,
} from "@solidariaplus/auth";
import type { DesktopBridge } from "@shared/ipc";
import { createIpcFetch, unwrap } from "./ipc";

/**
 * The AuthClient that the shared screens expect, backed by the session of the main process. It
 * keeps the claims only; neither the access token nor the refresh token reach the renderer.
 */
export function createDesktopAuthClient(
  config: AuthRuntimeConfig,
  bridge: DesktopBridge,
  initialClaims?: AuthClaims,
): AuthClient {
  let claims = initialClaims;
  const listeners = new Set<AuthStateListener>();
  const emit = (next: AuthClaims | undefined) => {
    if (next === undefined && claims === undefined) return;
    claims = next;
    for (const listener of listeners) listener(next);
  };
  bridge.onSessionChanged(emit);

  return {
    config,
    fetch: createIpcFetch(bridge),
    // Resolves when the sign-in window finishes, unlike the web client, which leaves the page.
    async signIn() {
      emit(unwrap(await bridge.signIn()));
    },
    async completeSignIn() {
      if (!claims) throw new AuthError("session_expired");
      return claims;
    },
    async restoreSession() {
      emit(unwrap(await bridge.restoreSession()));
      return claims;
    },
    async signOut(scope = "current") {
      unwrap(await bridge.signOut(scope));
      emit(undefined);
    },
    getAccessToken: () =>
      Promise.reject(new AuthError("FORBIDDEN", "The renderer has no access to tokens")),
    getClaims: () => claims,
    isAuthenticated: () => claims !== undefined,
    subscribe(listener) {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
  };
}
