import { createAuthClient, MemoryRefreshTokenVault } from "@solidariaplus/auth";
import type { AuthorizationTransaction } from "@solidariaplus/auth";
import * as WebBrowser from "expo-web-browser";
import { loadConfig } from "../config/runtime-config";
import { createMobileFetch } from "./mobile-fetch";
import { createPlatformAdapter, SignInCancelled } from "./platform-adapter";

jest.mock("expo-web-browser", () => ({ openAuthSessionAsync: jest.fn() }));

// Global in Node and Hermes, but not declared by the React Native types.
declare const btoa: (value: string) => string;

const openAuthSession = jest.mocked(WebBrowser.openAuthSessionAsync);
const config = loadConfig({}, true);
// What a release build receives from SOLIDARIA_PUBLIC_ORIGIN; no real environment is committed.
const qa = {
  issuer: "https://qa.example.test/auth",
  apiEndpoint: "https://qa.example.test/api",
};

const crypto = {
  randomBytes: (length: number) => new Uint8Array(length).fill(7),
  sha256: async () => new Uint8Array(32),
};

function transactions() {
  let saved: AuthorizationTransaction | undefined;
  return {
    save: async (value: AuthorizationTransaction) => void (saved = value),
    take: async () => {
      const value = saved;
      saved = undefined;
      return value;
    },
  };
}

function jwt(payload: object): string {
  return `header.${btoa(JSON.stringify(payload))}.signature`;
}

const memoryValue = () => {
  const vault = new MemoryRefreshTokenVault();
  return {
    read: () => vault.read(),
    write: jest.fn((value: string) => vault.write(value)),
    clear: () => vault.clear(),
  };
};

function setup(baseFetch: jest.Mock) {
  const vault = memoryValue();
  const idTokens = memoryValue();
  const adapter = createPlatformAdapter({
    redirectUri: config.redirectUri,
    refreshTokenVault: vault,
    transactionStore: transactions(),
  });
  const client = createAuthClient(config, adapter, {
    crypto,
    fetch: createMobileFetch(config.endpoints.token, idTokens, baseFetch),
  });
  return { client, vault, idTokens };
}

/** Answers the authorization request as MS-17 would, echoing its state. */
function approveSignIn() {
  openAuthSession.mockImplementation(async (url) => {
    const state = new URL(url).searchParams.get("state");
    return { type: "success", url: `${config.redirectUri}?code=abc&state=${state}` };
  });
}

function tokenResponse(refreshToken: string) {
  const body = {
    access_token: jwt({ sub: "s", roles: ["MEMBER"] }),
    token_type: "Bearer",
    expires_in: 30,
    refresh_token: refreshToken,
    // The nonce comes from the same fixed random bytes as the request.
    id_token: jwt({ nonce: "BwcHBwcHBwcHBwcHBwcHBw" }),
  };
  const response = { ok: true, status: 200, json: async () => body };
  return { ...response, clone: () => response };
}

describe("mobile authentication", () => {
  it("signs in, stores the rotating refresh token and never sends cookies", async () => {
    const baseFetch = jest
      .fn()
      .mockResolvedValueOnce(tokenResponse("first"))
      .mockResolvedValueOnce(tokenResponse("second"));
    const { client, vault, idTokens } = setup(baseFetch);
    approveSignIn();

    await client.signIn();
    await client.completeSignIn();
    expect(await vault.read()).toBe("first");
    expect(idTokens.write).toHaveBeenCalled();

    // The token above expires within the renewal window.
    await client.getAccessToken();
    expect(await vault.read()).toBe("second");
    expect(baseFetch.mock.calls.map(([, init]) => init.credentials)).toEqual(["omit", "omit"]);
  });

  it("reports a closed browser as a cancellation", async () => {
    const { client } = setup(jest.fn());
    openAuthSession.mockResolvedValue({ type: "dismiss" } as never);

    await client.signIn();

    await expect(client.completeSignIn()).rejects.toBeInstanceOf(SignInCancelled);
  });

  it("rejects a redirect that does not match the request", async () => {
    const baseFetch = jest.fn();
    const { client } = setup(baseFetch);
    openAuthSession.mockResolvedValue({
      type: "success",
      url: `${config.redirectUri}?code=abc&state=forged`,
    });

    await client.signIn();

    await expect(client.completeSignIn()).rejects.toMatchObject({ code: "state_mismatch" });
    expect(baseFetch).not.toHaveBeenCalled();
  });
});

describe("runtime configuration", () => {
  it("falls back to localhost only in development", () => {
    expect(config.issuer).toBe("http://localhost:5173/auth");
    expect(() => loadConfig({}, false)).toThrow(/issuer is required/);
  });

  it("builds a release configuration for QA over HTTPS", () => {
    const loaded = loadConfig(qa, false);
    expect(loaded.endpoints.authorization).toMatch(/^https:\/\/.+\/auth\/oauth2\/authorize$/);
    expect(loaded.apiEndpoint).toMatch(/^https:\/\/.+\/api$/);
    expect(loaded.clientId).toBe("solidaria-mobile");
  });

  it("takes the environment values", () => {
    const loaded = loadConfig(
      { issuer: "https://example.ec/auth", apiEndpoint: "https://example.ec/api" },
      false,
    );
    expect(loaded.endpoints.token).toBe("https://example.ec/auth/oauth2/token");
  });
});
