import { defineConfig, devices } from "@playwright/test";
import { existsSync } from "node:fs";
import { GATEWAY_PORT } from "./e2e/support/fake-gateway";

// BASE_URL points the tests at a deployed environment (QA); without it they run against the dev
// server and a fake gateway. `--project auth` or `--project members` runs one domain.
const domains = [
  { name: "auth", testDir: "./e2e/auth" },
  { name: "members", testDir: "../../packages/members-features/e2e" },
  { name: "savings", testDir: "../../packages/savings-features/e2e" },
  { name: "contributions", testDir: "../../packages/contributions-features/e2e" },
  { name: "teller", testDir: "../../packages/teller-features/e2e" },
].filter(({ testDir }) => existsSync(testDir));
const baseURL = process.env["BASE_URL"] ?? "http://localhost:5173";
const gateway = `http://127.0.0.1:${GATEWAY_PORT}`;

export default defineConfig({
  globalSetup: "./e2e/support/global-setup.ts",
  forbidOnly: !!process.env["CI"],
  retries: process.env["CI"] ? 2 : 0,
  workers: 1,
  reporter: process.env["CI"] ? [["list"], ["html", { open: "never" }]] : "list",
  use: {
    baseURL,
    trace: "retain-on-failure",
    // The public URL of a deployed environment needs the header that the edge adds.
    extraHTTPHeaders: process.env["ORIGIN_VERIFY"]
      ? { "X-Origin-Verify": process.env["ORIGIN_VERIFY"] }
      : undefined,
  },
  // One project per domain; the tests of a domain live with its package, so a release that does not
  // carry the package does not carry its tests.
  projects: domains.map(({ name, testDir }) => ({
    name,
    testDir,
    use: { ...devices["Desktop Chrome"] },
  })),
  webServer: process.env["BASE_URL"]
    ? undefined
    : {
        command: "pnpm exec vite",
        url: baseURL,
        reuseExistingServer: !process.env["CI"],
        env: {
          IDENTITY_ACCESS_URL: gateway,
          MEMBER_MANAGEMENT_URL: gateway,
          CORE_SAVINGS_URL: gateway,
          INTEREST_AND_CONTRIBUTIONS_URL: gateway,
          TELLER_TRANSACTIONS_URL: gateway,
        },
      },
});
