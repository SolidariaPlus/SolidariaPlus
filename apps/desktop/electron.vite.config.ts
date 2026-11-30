import react from "@vitejs/plugin-react";
import { defineConfig } from "electron-vite";
import { join } from "node:path";

export default defineConfig(({ mode }) => {
  const desktopEnvironment =
    process.env["SOLIDARIA_ENV"] ?? (mode === "development" ? "development" : "production");

  return {
    main: {
      define: {
        "process.env.SOLIDARIA_ENV": JSON.stringify(desktopEnvironment),
      },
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
      // 5173 belongs to the web client; both must be able to run at the same time.
      server: { port: 5175, strictPort: true },
      define: {
        "process.env.NODE_ENV": JSON.stringify(
          mode === "development" ? "development" : "production",
        ),
      },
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
  };
});
