import { app } from "electron";
import { join } from "node:path";
import { readFileSync } from "node:fs";
import type { AuthRuntimeConfig } from "@solidariaplus/auth";
import { loadRuntimeConfig } from "@solidariaplus/auth";

let cachedConfig: AuthRuntimeConfig | undefined;

export async function loadMainRuntimeConfig(): Promise<AuthRuntimeConfig> {
  if (cachedConfig) return cachedConfig;

  const env = process.env["SOLIDARIA_ENV"] ?? (app.isPackaged ? "production" : "development");
  const configEnvironment = env === "development" ? "local" : env;
  const configFileName = `runtime-config.${configEnvironment}.json`;

  const possiblePaths = [
    join(__dirname, "../../src/renderer/public", configFileName),
    join(__dirname, "../renderer", configFileName),
    join(app.getAppPath(), "src", "renderer", "public", configFileName),
    join(app.getAppPath(), "out", "renderer", configFileName),
    join(process.resourcesPath, "renderer", configFileName),
    join(process.resourcesPath, "renderer", "public", configFileName),
  ];

  for (const configPath of possiblePaths) {
    let content: string;
    try {
      content = readFileSync(configPath, "utf-8");
    } catch (error) {
      if ((error as NodeJS.ErrnoException).code === "ENOENT") continue;
      throw error;
    }

    cachedConfig = await loadRuntimeConfig(async () => JSON.parse(content));
    return cachedConfig;
  }

  throw new Error(`Unable to load ${configFileName}; searched: ${possiblePaths.join(", ")}`);
}

export function getCachedConfig(): AuthRuntimeConfig | undefined {
  return cachedConfig;
}

export function clearConfigCache(): void {
  cachedConfig = undefined;
}
