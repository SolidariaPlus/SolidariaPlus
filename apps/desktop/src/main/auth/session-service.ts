import type { AuthClaims, AuthClient, SignOutScope } from "@solidariaplus/auth";

/** Owns the session in the main process; the renderer drives it through IPC. */
export class SessionService {
  private pendingSignIn: Promise<AuthClaims> | undefined;

  constructor(
    private readonly client: AuthClient,
    private readonly focusSignIn: () => void,
  ) {}

  restoreSession(): Promise<AuthClaims | undefined> {
    return this.client.restoreSession();
  }

  /** A second request while the window is open joins the first one. */
  signIn(): Promise<AuthClaims> {
    if (this.pendingSignIn) {
      this.focusSignIn();
      return this.pendingSignIn;
    }
    this.pendingSignIn = this.runSignIn().finally(() => {
      this.pendingSignIn = undefined;
    });
    return this.pendingSignIn;
  }

  signOut(scope: SignOutScope): Promise<void> {
    return this.client.signOut(scope);
  }

  private async runSignIn(): Promise<AuthClaims> {
    await this.client.signIn();
    return this.client.completeSignIn();
  }
}
