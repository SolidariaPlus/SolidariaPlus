import type { PlatformAdapter, RefreshTokenVault, TransactionStore } from "@solidariaplus/auth";
import * as WebBrowser from "expo-web-browser";

/** The user closed the browser before finishing: not an error worth reporting. */
export class SignInCancelled extends Error {
  constructor() {
    super("The sign-in browser was closed");
    this.name = "SignInCancelled";
  }
}

export interface MobilePlatformAdapter extends PlatformAdapter {
  /** Hands over a redirect that arrived as a deep link, after Android recreated the app. */
  deliverRedirect(url: string): void;
}

export function createPlatformAdapter(options: {
  readonly redirectUri: string;
  readonly refreshTokenVault: RefreshTokenVault;
  readonly transactionStore: TransactionStore;
}): MobilePlatformAdapter {
  let pending: Promise<URL> | undefined;
  return {
    refreshTokenVault: options.refreshTokenVault,
    transactionStore: options.transactionStore,

    async openAuthorization(url) {
      pending = WebBrowser.openAuthSessionAsync(url.toString(), options.redirectUri).then(
        (result) => {
          if (result.type !== "success") throw new SignInCancelled();
          return new URL(result.url);
        },
      );
      // receiveRedirect reports the failure; this only avoids an unhandled rejection meanwhile.
      pending.catch(() => undefined);
    },

    receiveRedirect() {
      const redirect = pending ?? Promise.reject(new SignInCancelled());
      pending = undefined;
      return redirect;
    },

    deliverRedirect(url) {
      pending = Promise.resolve(new URL(url));
    },
  };
}
