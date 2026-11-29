import { app } from "electron";
import { join } from "node:path";
import { readFileSync } from "node:fs";
import type { AuthRuntimeConfig } from "@solidariaplus/auth";
import { loadRuntimeConfig, jsonConfigSource } from "@solidariaplus/auth";

let cachedConfig: AuthRuntimeConfig | undefined;

export async function loadMainRuntimeConfig(): Promise<AuthRuntimeConfig> {
  if (cachedConfig) return cachedConfig;

  const env = process.env.NODE_ENV ?? "development";
  const isDev = env === "development";
  const configFileName = isDev ? "runtime-config.local.json" : `runtime-config.${env}.json`;

  const possiblePaths = [
    join(app.getAppPath(), "src", "renderer", "public", configFileName),
    join(process.resourcesPath, "renderer", "public", configFileName),
    join(app.getAppPath(), "public", configFileName),
  ];

  let configSource: (() => Promise<unknown>) | undefined;

  for (const configPath of possiblePaths) {
    try {
      const content = readFileSync(configPath, "utf-8");
      const parsed = JSON.parse(content);
      configSource = async () => parsed;
      break;
    } catch {
      continue;
    }
  }

  if (!configSource) {
    const fallbackPath = possiblePaths[0];
    configSource = jsonConfigSource(`file://${fallbackPath}`);
  }

  cachedConfig = await loadRuntimeConfig(configSource);
  return cachedConfig;
}

export function getCachedConfig(): AuthRuntimeConfig | undefined {
  return cachedConfig;
}

export function clearConfigCache(): void {
  cachedConfig = undefined;
}
