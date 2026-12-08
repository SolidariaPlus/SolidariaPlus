import react from "@vitejs/plugin-react";
import { defineConfig } from "electron-vite";
import { join } from "node:path";
import { resolveEnvironment } from "./scripts/environment.mjs";

export default defineConfig(({ command }) => {
  const environment = resolveEnvironment();
  const alias = { "@shared": join(__dirname, "src/shared") };

  return {
    main: {
      define: {
        __SOLIDARIA_CONFIG__: JSON.stringify(environment.config),
        __SOLIDARIA_APP_ID__: JSON.stringify(environment.appId),
      },
      build: {
        lib: { entry: join(__dirname, "src/main/index.ts"), formats: ["cjs"] },
      },
      resolve: { alias },
    },
    preload: {
      build: {
        lib: { entry: join(__dirname, "src/preload/index.ts"), formats: ["cjs"] },
      },
      resolve: { alias },
    },
    renderer: {
      // 5173 belongs to the web client; both must be able to run at the same time.
      server: { port: 5175, strictPort: true },
      build: {
        rollupOptions: { input: join(__dirname, "src/renderer/index.html") },
      },
      plugins: [
        react(),
        {
          // Vite's refresh preamble is an inline script; only the dev server may relax the CSP.
          name: "dev-content-security-policy",
          transformIndexHtml: (html: string) =>
            command === "serve"
              ? html.replace("script-src 'self'", "script-src 'self' 'unsafe-inline'")
              : html,
        },
      ],
      resolve: { alias },
    },
  };
});
