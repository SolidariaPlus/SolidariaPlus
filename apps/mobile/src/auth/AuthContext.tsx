import { isAuthError, type AuthClaims, type SignOutScope } from "@solidariaplus/auth";
import {
  createContext,
  use,
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from "react";
import type { MobileSession } from "./create-session";
import { SignInCancelled } from "./platform-adapter";

export type AuthState =
  | { readonly status: "restoring" }
  /** There is a stored session, but the server cannot be reached to renew it. */
  | { readonly status: "unreachable" }
  | { readonly status: "anonymous"; readonly reason?: "signed-out" | "expired" }
  | { readonly status: "signing-in" }
  | { readonly status: "failed"; readonly code: string }
  | { readonly status: "authenticated"; readonly claims: AuthClaims };

export interface AuthContextValue {
  readonly state: AuthState;
  signIn(): Promise<void>;
  /** Tries to recover a stored session again. */
  retry(): Promise<void>;
  /** Rejects, keeping the session, when the server does not confirm the revocation. */
  signOut(scope: SignOutScope): Promise<void>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({
  session,
  children,
}: {
  readonly session: MobileSession;
  readonly children: ReactNode;
}) {
  const [state, setState] = useState<AuthState>({ status: "restoring" });
  const signingOut = useRef(false);
  const { client } = session;

  const showFailure = useCallback((error: unknown) => {
    if (error instanceof SignInCancelled) setState({ status: "anonymous" });
    else setState({ status: "failed", code: isAuthError(error) ? error.code : "invalid_response" });
  }, []);

  const finishSignIn = useCallback(async () => {
    const claims = await client.completeSignIn();
    setState({ status: "authenticated", claims });
  }, [client]);

  const restore = useCallback(async () => {
    try {
      const claims = await client.restoreSession();
      if (claims) setState({ status: "authenticated", claims });
      else setState({ status: "anonymous" });
    } catch {
      setState({ status: "unreachable" });
    }
  }, [client]);

  const retry = useCallback(async () => {
    setState({ status: "restoring" });
    await restore();
  }, [restore]);

  const started = useRef(false);
  useEffect(() => {
    // The pending authorization can be consumed only once.
    if (started.current) return;
    started.current = true;
    const start = async () => {
      if (await session.takeInitialRedirect()) await finishSignIn().catch(showFailure);
      else await restore();
    };
    void start().catch(showFailure);
  }, [session, restore, finishSignIn, showFailure]);

  useEffect(
    () =>
      client.subscribe((claims) => {
        if (claims) {
          setState({ status: "authenticated", claims });
          return;
        }
        if (signingOut.current) return;
        // The client drops the access token on any renewal error. The refresh token survives
        // unless the server rejected it, which tells a lost connection from an expired session.
        void session.hasStoredSession().then((stored) => {
          setState(stored ? { status: "unreachable" } : { status: "anonymous", reason: "expired" });
        });
      }),
    [client, session],
  );

  const signIn = useCallback(async () => {
    setState({ status: "signing-in" });
    try {
      await client.signIn();
      await finishSignIn();
    } catch (error) {
      showFailure(error);
    }
  }, [client, finishSignIn, showFailure]);

  const signOut = useCallback(
    async (scope: SignOutScope) => {
      signingOut.current = true;
      try {
        await client.signOut(scope);
      } catch (error) {
        // A failed renewal during sign-out leaves no access token behind.
        if (!client.isAuthenticated()) {
          const stored = await session.hasStoredSession();
          setState(stored ? { status: "unreachable" } : { status: "anonymous", reason: "expired" });
        }
        throw error;
      } finally {
        signingOut.current = false;
      }
      setState({ status: "anonymous", reason: "signed-out" });
      await session.endBrowserSession().catch(() => undefined);
    },
    [client, session],
  );

  const value = useMemo(() => ({ state, signIn, retry, signOut }), [state, signIn, retry, signOut]);

  return <AuthContext value={value}>{children}</AuthContext>;
}

export function useAuth(): AuthContextValue {
  const value = use(AuthContext);
  if (!value) throw new Error("useAuth must be used inside an AuthProvider");
  return value;
}
