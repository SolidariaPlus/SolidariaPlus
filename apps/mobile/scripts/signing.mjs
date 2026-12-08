// Release signing key. The repository is public, so the key and its password live outside it.
import { existsSync, readFileSync } from "node:fs";
import { homedir } from "node:os";
import { join } from "node:path";

export const SIGNING_DIR = join(homedir(), ".solidariaplus");
export const KEYSTORE = join(SIGNING_DIR, "mobile-release.keystore");
export const PROPERTIES = join(SIGNING_DIR, "signing.properties");
export const KEY_ALIAS = "solidariaplus";

/** Environment variables win over the local properties file. */
export function signingEnvironment() {
  const file = existsSync(PROPERTIES)
    ? Object.fromEntries(
        readFileSync(PROPERTIES, "utf8")
          .split(/\r?\n/)
          .filter((line) => line.includes("="))
          .map((line) => [line.slice(0, line.indexOf("=")), line.slice(line.indexOf("=") + 1)]),
      )
    : {};
  const signing = {
    SOLIDARIA_KEYSTORE: process.env.SOLIDARIA_KEYSTORE ?? KEYSTORE,
    SOLIDARIA_KEYSTORE_PASSWORD: process.env.SOLIDARIA_KEYSTORE_PASSWORD ?? file.password,
    SOLIDARIA_KEY_ALIAS: process.env.SOLIDARIA_KEY_ALIAS ?? file.alias ?? KEY_ALIAS,
  };
  if (!existsSync(signing.SOLIDARIA_KEYSTORE) || !signing.SOLIDARIA_KEYSTORE_PASSWORD) {
    throw new Error("No signing key. Create it once with: pnpm run apk:key");
  }
  return signing;
}
