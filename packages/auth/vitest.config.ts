import { defineConfig } from "vitest/config";

export default defineConfig({
  test: {
    coverage: { thresholds: { lines: 80 } },
    environment: "node",
    include: ["src/**/*.test.ts"],
  },
});
