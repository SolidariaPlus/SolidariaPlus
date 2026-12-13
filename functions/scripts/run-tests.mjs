// Runs the Node test runner. CI calls `pnpm run test --coverage`, but Node names that flag
// `--experimental-test-coverage`, so it is translated here.
import { spawnSync } from "node:child_process";

const withCoverage = process.argv.slice(2).includes("--coverage");
const args = ["--test", ...(withCoverage ? ["--experimental-test-coverage"] : [])];
const result = spawnSync(process.execPath, args, { stdio: "inherit" });
process.exit(result.status ?? 1);
