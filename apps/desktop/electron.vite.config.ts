import react from "@vitejs/plugin-react";
import { defineConfig } from "electron-vite";
import { join } from "node:path";

export default defineConfig({
  main: {
    build: {
      lib: {
        entry: join(__dirname, "src/main/index.ts"),
        formats: ["cjs"],
      },
      rollupOptions: {
        external: ["electron"],
      },
    },
    resolve: {
      alias: {
        "@main": join(__dirname, "src/main"),
        "@shared": join(__dirname, "src/shared"),
      },
    },
  },
  preload: {
    build: {
      lib: {
        entry: join(__dirname, "src/preload/index.ts"),
        formats: ["cjs"],
      },
    },
    resolve: {
      alias: {
        "@shared": join(__dirname, "src/shared"),
      },
    },
  },
  renderer: {
    build: {
      lib: {
        entry: join(__dirname, "src/renderer/index.html"),
        formats: ["es"],
      },
      outDir: join(__dirname, "out/renderer"),
    },
    plugins: [react()],
    resolve: {
      alias: {
        "@renderer": join(__dirname, "src/renderer/src"),
        "@shared": join(__dirname, "src/shared"),
      },
    },
  },
});
