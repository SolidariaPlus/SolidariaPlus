// Single source of what changes between environments. Read at build time by electron.vite.config.ts
// and electron-builder.config.cjs, so an installed app cannot be pointed at another server.
import { readFileSync } from "node:fs";

const APPS = {
  dev: { productName: "SolidariaPlus Dev", appId: "com.solidariaplus.desktop.dev" },
  qa: { productName: "SolidariaPlus QA", appId: "com.solidariaplus.desktop.qa" },
  prod: { productName: "SolidariaPlus", appId: "com.solidariaplus.desktop" },
};

export function resolveEnvironment(env = process.env) {
  const name = env["SOLIDARIA_ENV"] || "dev";
  const app = APPS[name];
  if (!app) throw new Error(`SOLIDARIA_ENV must be dev, qa or prod, not "${name}"`);

  // Only dev has a committed URL (localhost). QA and Production get the invoke URL of the HTTP API
  // from the PUBLIC_ORIGIN variable of their GitHub environment, because it belongs to the account.
  const file =
    name === "dev"
      ? JSON.parse(readFileSync(new URL("../environments/dev.json", import.meta.url), "utf8"))
      : {};
  const origin = env["SOLIDARIA_PUBLIC_ORIGIN"]?.replace(/\/+$/, "");
  const issuer = origin ? `${origin}/auth` : file.issuer;
  const apiEndpoint = origin ? `${origin}/api` : file.apiEndpoint;
  // MS-03, MS-04 and MS-08 run in account slot A2, behind its own HTTP API.
  const savingsOrigin = env["SOLIDARIA_SAVINGS_ORIGIN"]?.replace(/\/+$/, "");
  const savingsApiEndpoint = savingsOrigin ? `${savingsOrigin}/api` : apiEndpoint;
  if (!issuer || !apiEndpoint) {
    throw new Error(`The ${name} build needs SOLIDARIA_PUBLIC_ORIGIN`);
  }
  if (name !== "dev" && ![issuer, savingsApiEndpoint].every((url) => url.startsWith("https://"))) {
    throw new Error(`The ${name} build only accepts https origins`);
  }

  return {
    name,
    ...app,
    config: {
      issuer,
      apiEndpoint,
      savingsApiEndpoint,
      clientId: "solidaria-desktop",
      // Registered in MS-17. Nothing listens on it: the sign-in window intercepts the redirect.
      redirectUri: "http://127.0.0.1/callback",
    },
  };
}
