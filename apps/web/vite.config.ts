import react from "@vitejs/plugin-react";
import { loadEnv } from "vite";
import { defineConfig } from "vitest/config";

const DEV_ORIGIN_HOST = "localhost:5173";

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, ".", "");
  const identityAccessService = env["IDENTITY_ACCESS_URL"] ?? "http://localhost:8097";
  return {
    plugins: [react()],
    server: {
      port: 5173,
      strictPort: true,
      proxy: {
        // MS-01 member-management-service (GraphQL).
        "/api/membership/member-management": {
          target: env["MEMBER_MANAGEMENT_URL"] ?? "http://localhost:8081",
        },
        // MS-03 core-savings-service; a local run serves GraphQL at /graphql.
        "/api/savings/core-savings": {
          target: env["CORE_SAVINGS_URL"] ?? "http://localhost:8083",
          rewrite: (path) => path.replace("/api/savings/core-savings", ""),
        },
        // MS-04 interest-and-contributions-service; a local run serves GraphQL at /graphql.
        "/api/savings/interest-and-contributions": {
          target: env["INTEREST_AND_CONTRIBUTIONS_URL"] ?? "http://localhost:8084",
          rewrite: (path) => path.replace("/api/savings/interest-and-contributions", ""),
        },
        // MS-08 teller-transactions-service; a local run serves GraphQL at /graphql.
        "/api/cash/teller-transactions": {
          target: env["TELLER_TRANSACTIONS_URL"] ?? "http://localhost:8088",
          rewrite: (path) => path.replace("/api/cash/teller-transactions", ""),
        },
        "/auth": {
          target: identityAccessService,
          changeOrigin: false,
          headers: {
            "X-Forwarded-Host": DEV_ORIGIN_HOST,
            "X-Forwarded-Proto": "http",
          },
        },
      },
    },
    test: {
      coverage: { thresholds: { lines: 80 } },
      environment: "jsdom",
      exclude: ["e2e/**", "node_modules/**"],
      testTimeout: 15_000,
    },
  };
});
