import { vi } from "vitest";

const mockAuthAPI = {
  getConfig: vi.fn().mockResolvedValue({
    issuer: "http://localhost:5173/auth",
    clientId: "solidaria-desktop",
    redirectUri: "http://127.0.0.1:0/callback",
    apiEndpoint: "http://localhost:5173/api",
    scopes: ["openid", "offline_access"],
    endpoints: {
      authorization: "http://localhost:5173/auth/oauth2/authorize",
      token: "http://localhost:5173/auth/oauth2/token",
      sessions: "http://localhost:5173/auth/sessions",
      activation: "http://localhost:5173/auth/activate",
    },
  }),
  getSession: vi.fn().mockResolvedValue({
    accessToken: "mock-access-token",
    claims: {
      subject: "test-user",
      roles: ["TELLER"],
      functions: [],
      memberId: undefined,
      expiresAt: Date.now() + 3600000,
      authenticatedAt: Date.now(),
      authenticationMethods: ["pwd"],
      sessionId: "test-session",
    },
  }),
  signIn: vi.fn().mockResolvedValue(undefined),
  signOut: vi.fn().mockResolvedValue(undefined),
  onAuthStateChange: vi.fn((listener) => {
    listener({
      subject: "test-user",
      roles: ["TELLER"],
      functions: [],
      memberId: undefined,
      expiresAt: Date.now() + 3600000,
      authenticatedAt: Date.now(),
      authenticationMethods: ["pwd"],
      sessionId: "test-session",
    });
    return () => {};
  }),
  getAccessToken: vi.fn().mockResolvedValue("mock-access-token"),
  getClaims: vi.fn().mockResolvedValue({
    subject: "test-user",
    roles: ["TELLER"],
    functions: [],
    memberId: undefined,
    expiresAt: Date.now() + 3600000,
    authenticatedAt: Date.now(),
    authenticationMethods: ["pwd"],
    sessionId: "test-session",
  }),
  isAuthenticated: vi.fn().mockResolvedValue(true),
};

const mockWindowAPI = {
  minimize: vi.fn().mockResolvedValue(undefined),
  maximize: vi.fn().mockResolvedValue(undefined),
  close: vi.fn().mockResolvedValue(undefined),
  isMaximized: vi.fn().mockResolvedValue(false),
};

const mockAppAPI = {
  getVersion: vi.fn().mockResolvedValue("1.0.0"),
  quit: vi.fn().mockResolvedValue(undefined),
};

// Main-process tests run in the node environment, where there is no window.
if (typeof window !== "undefined") {
  Object.defineProperty(window, "solidaria", {
    value: { auth: mockAuthAPI, window: mockWindowAPI, app: mockAppAPI, platform: "win32" },
    writable: true,
  });
}
