import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import { dirname, resolve } from "node:path";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const reference = process.argv[2] ?? "HEAD^";
const baseline = spawnSync(
  "git",
  ["cat-file", "-e", `${reference}:contracts/proto/core_savings.proto`],
  { cwd: root, stdio: "ignore" },
);

if (baseline.status !== 0) {
  console.log("Core Savings Protobuf contract is new; no prior version to compare");
  process.exit(0);
}

const windows = process.platform === "win32";
const npx = windows ? "npx.cmd" : "npx";
const result = spawnSync(
  npx,
  [
    "--yes",
    "--package=@bufbuild/buf@1.76.0",
    "buf",
    "breaking",
    "contracts/proto",
    "--against",
    `.git#ref=${reference},subdir=contracts/proto`,
  ],
  { cwd: root, shell: windows, stdio: "inherit" },
);

if (result.error) {
  console.error(`Unable to run Buf breaking check: ${result.error.message}`);
  process.exit(1);
}
process.exit(result.status ?? 1);
