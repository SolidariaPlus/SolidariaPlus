import { spawn } from "node:child_process";
import { fileURLToPath } from "node:url";
import { dirname, resolve } from "node:path";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const windows = process.platform === "win32";
const wrapper = windows ? "gradlew.bat" : "./gradlew";
const child = spawn(wrapper, process.argv.slice(2), {
  cwd: root,
  shell: windows,
  stdio: "inherit",
});

child.on("error", (error) => {
  console.error(`Unable to start Gradle wrapper: ${error.message}`);
  process.exitCode = 1;
});

child.on("exit", (code, signal) => {
  if (signal) {
    process.kill(process.pid, signal);
    return;
  }
  process.exitCode = code ?? 1;
});
