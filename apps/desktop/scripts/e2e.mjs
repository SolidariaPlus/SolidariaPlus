// Builds the app against the fake gateway of the end-to-end tests and runs them.
import { execSync } from "node:child_process";
import { fileURLToPath } from "node:url";

const cwd = fileURLToPath(new URL("..", import.meta.url));
const env = {
  ...process.env,
  SOLIDARIA_ENV: "dev",
  SOLIDARIA_PUBLIC_ORIGIN: "http://127.0.0.1:5199",
};
const run = (command) => execSync(command, { cwd, env, stdio: "inherit" });

run("pnpm exec electron-vite build");
run("pnpm exec playwright test");
