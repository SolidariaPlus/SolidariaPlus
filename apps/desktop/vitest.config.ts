import react from "@vitejs/plugin-react";
import { defineConfig } from "vitest/config";
import { join } from "node:path";

export default defineConfig({
  plugins: [react()],
  test: {
    environment: "jsdom",
    include: ["src/**/*.test.{ts,tsx}"],
    setupFiles: ["./src/renderer/src/test/setup.ts"],
  },
  resolve: {
    alias: {
      "@renderer": join(__dirname, "src/renderer/src"),
      "@main": join(__dirname, "src/main"),
      "@shared": join(__dirname, "src/shared"),
    },
  },
});
