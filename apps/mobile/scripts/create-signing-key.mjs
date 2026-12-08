// Creates the release signing key once. Losing it means installed apps cannot be updated.
import { execFileSync } from "node:child_process";
import { randomBytes } from "node:crypto";
import { existsSync, mkdirSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { KEY_ALIAS, KEYSTORE, PROPERTIES, SIGNING_DIR } from "./signing.mjs";

if (existsSync(KEYSTORE) || existsSync(PROPERTIES)) {
  console.log(`A signing key already exists in ${SIGNING_DIR}; nothing changed.`);
  process.exit(0);
}

mkdirSync(SIGNING_DIR, { recursive: true });
const password = randomBytes(24).toString("base64url");
const keytool = process.env.JAVA_HOME ? join(process.env.JAVA_HOME, "bin", "keytool") : "keytool";
execFileSync(
  keytool,
  [
    "-genkeypair",
    ...["-keystore", KEYSTORE, "-storetype", "PKCS12", "-alias", KEY_ALIAS],
    ...["-keyalg", "RSA", "-keysize", "4096", "-validity", "10000"],
    ...["-dname", "CN=SolidariaPlus, C=EC"],
    // Read from the environment so the password never appears in a command line.
    ...["-storepass:env", "SOLIDARIA_KEYSTORE_PASSWORD"],
  ],
  { stdio: "inherit", env: { ...process.env, SOLIDARIA_KEYSTORE_PASSWORD: password } },
);
writeFileSync(PROPERTIES, `alias=${KEY_ALIAS}\npassword=${password}\n`, { mode: 0o600 });
console.log(`Signing key created. Back up the whole folder: ${SIGNING_DIR}`);
