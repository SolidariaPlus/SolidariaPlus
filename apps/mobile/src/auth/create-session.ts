import { createAuthClient, type AuthClient, type AuthRuntimeConfig } from "@solidariaplus/auth";
import * as Linking from "expo-linking";
import * as WebBrowser from "expo-web-browser";
import { expoCryptoProvider } from "./expo-crypto-provider";
import { createMobileFetch } from "./mobile-fetch";
import { createPlatformAdapter } from "./platform-adapter";
import { idTokenStore, refreshTokenVault, transactionStore } from "./secure-store";

/** What the application needs from the platform to hold a session. */
export interface MobileSession {
  readonly client: AuthClient;
  hasStoredSession(): Promise<boolean>;
  /** Redirect that started the app, if Android killed it while the browser was open. */
  takeInitialRedirect(): Promise<boolean>;
  endBrowserSession(): Promise<void>;
}

export function createMobileSession(config: AuthRuntimeConfig): MobileSession {
  const platform = createPlatformAdapter({
    redirectUri: config.redirectUri,
    refreshTokenVault,
    transactionStore,
  });
  const client = createAuthClient(config, platform, {
    crypto: expoCryptoProvider,
    fetch: createMobileFetch(config.endpoints.token, idTokenStore),
  });
  return {
    client,
    hasStoredSession: async () => (await refreshTokenVault.read()) !== undefined,
    async takeInitialRedirect() {
      const url = await Linking.getInitialURL();
      if (!url?.startsWith(config.redirectUri)) return false;
      platform.deliverRedirect(url);
      return true;
    },
    async endBrowserSession() {
      const idToken = await idTokenStore.read();
      if (!idToken) return;
      // DELETE /sessions revokes the tokens but not the cookie session of the browser, which would
      // sign the same person in again without a password.
      await WebBrowser.openBrowserAsync(
        `${config.issuer}/connect/logout?id_token_hint=${encodeURIComponent(idToken)}`,
      );
      await idTokenStore.clear();
    },
  };
}
