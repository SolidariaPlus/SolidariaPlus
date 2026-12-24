import { parseRuntimeConfig } from "@solidariaplus/auth";
import type { DesktopConfig } from "@shared/ipc";

// Injected by electron.vite.config.ts from scripts/environment.mjs.
declare const __SOLIDARIA_CONFIG__: unknown;
declare const __SOLIDARIA_APP_ID__: string;

export function parseDesktopConfig(raw: unknown): DesktopConfig {
  const config = parseRuntimeConfig(raw);
  const savings = (raw as { savingsApiEndpoint?: unknown }).savingsApiEndpoint;
  // Reuses the URL validation of the runtime configuration.
  const { apiEndpoint } = parseRuntimeConfig({
    ...config,
    apiEndpoint: savings ?? config.apiEndpoint,
  });
  return Object.freeze({ ...config, savingsApiEndpoint: apiEndpoint });
}

export function loadDesktopConfig(): DesktopConfig {
  return parseDesktopConfig(__SOLIDARIA_CONFIG__);
}

export function desktopAppId(): string {
  return __SOLIDARIA_APP_ID__;
}
