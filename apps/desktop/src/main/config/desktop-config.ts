import { parseRuntimeConfig, type AuthRuntimeConfig } from "@solidariaplus/auth";

// Injected by electron.vite.config.ts from environments/<env>.json.
declare const __SOLIDARIA_CONFIG__: unknown;
declare const __SOLIDARIA_APP_ID__: string;

export function loadDesktopConfig(): AuthRuntimeConfig {
  return parseRuntimeConfig(__SOLIDARIA_CONFIG__);
}

export function desktopAppId(): string {
  return __SOLIDARIA_APP_ID__;
}
