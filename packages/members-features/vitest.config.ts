import { defineConfig } from "vitest/config";

export default defineConfig({
  test: {
    coverage: { thresholds: { lines: 80 } },
    environment: "jsdom",
    exclude: ["e2e/**", "node_modules/**"],
    testTimeout: 15_000,
  },
});
