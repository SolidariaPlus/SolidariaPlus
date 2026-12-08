import { parseRuntimeConfig, type AuthRuntimeConfig } from "@solidariaplus/auth";

/** Registered in MS-17; the scheme must match the one declared in app.json. */
export const CLIENT_ID = "solidaria-mobile";
export const REDIRECT_URI = "ec.solidariaplus.mobile:/oauth2/callback";

// Reached from the phone through `adb reverse tcp:5173 tcp:5173` (Vite proxy of apps/web).
const LOCAL_ORIGIN = "http://localhost:5173";

export interface ConfigEnvironment {
  readonly issuer?: string;
  readonly apiEndpoint?: string;
}

export function loadConfig(
  environment: ConfigEnvironment = {
    // Expo inlines EXPO_PUBLIC_* only when each one is read literally.
    issuer: process.env.EXPO_PUBLIC_ISSUER,
    apiEndpoint: process.env.EXPO_PUBLIC_API_ENDPOINT,
  },
  development: boolean = __DEV__,
): AuthRuntimeConfig {
  const fallback = (path: string) => (development ? `${LOCAL_ORIGIN}${path}` : undefined);
  return parseRuntimeConfig({
    issuer: environment.issuer || fallback("/auth"),
    apiEndpoint: environment.apiEndpoint || fallback("/api"),
    clientId: CLIENT_ID,
    redirectUri: REDIRECT_URI,
  });
}
