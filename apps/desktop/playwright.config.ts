import { defineConfig } from "@playwright/test";

// The tests launch the built app (out/) with Electron, so there is no web server or browser project.
export default defineConfig({
  testDir: "./tests/e2e",
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 2 : 0,
  workers: 1,
  reporter: "html",
});
