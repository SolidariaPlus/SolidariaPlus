import react from "@vitejs/plugin-react";
import { defineConfig } from "vitest/config";
import { join } from "node:path";

export default defineConfig({
  plugins: [react()],
  test: {
    coverage: { thresholds: { lines: 80 } },
    environment: "jsdom",
    include: ["src/**/*.test.{ts,tsx}"],
    testTimeout: 15_000,
  },
  resolve: {
    alias: {
      "@shared": join(__dirname, "src/shared"),
    },
  },
});
