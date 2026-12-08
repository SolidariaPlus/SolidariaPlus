// Builds the Windows installer of one environment: node scripts/dist.mjs <dev|qa|prod>
// Optional: SOLIDARIA_VERSION (set by CI from the git tag) and SOLIDARIA_PUBLIC_ORIGIN.
import { execSync } from "node:child_process";
import { createHash } from "node:crypto";
import { readFileSync, rmSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import { resolveEnvironment } from "./environment.mjs";

const appDir = fileURLToPath(new URL("..", import.meta.url));
const env = { ...process.env, SOLIDARIA_ENV: process.argv[2] ?? "qa" };
const environment = resolveEnvironment(env);
const version = env["SOLIDARIA_VERSION"] || "0.0.0";
const run = (command) => execSync(command, { cwd: appDir, env, stdio: "inherit" });

rmSync(join(appDir, "dist"), { recursive: true, force: true });
run('pnpm --filter "@solidariaplus/desktop^..." build');
run("pnpm run build");
run("pnpm exec electron-builder --config electron-builder.config.cjs --win --x64 --publish never");

const installer = `solidariaplus-${environment.name}-v${version}.exe`;
const hash = createHash("sha256")
  .update(readFileSync(join(appDir, "dist", installer)))
  .digest("hex");
writeFileSync(join(appDir, "dist", `${installer}.sha256`), `${hash}  ${installer}\n`);
console.log(`\ndist/${installer} -> ${environment.config.issuer}`);
