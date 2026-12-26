// @vitest-environment node
import { AuthError, type AuthClient } from "@solidariaplus/auth";
import { mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { describe, expect, it, vi } from "vitest";
import { resolveEnvironment } from "../../scripts/environment.mjs";
import { createApiForwarder, isAllowedRequest } from "./api/api-forwarder";
import { isAllowedNavigation, isRedirect } from "./auth/auth-navigation";
import { ElectronPlatformAdapter } from "./auth/electron-platform-adapter";
import { SessionService } from "./auth/session-service";
import { parseDesktopConfig } from "./config/desktop-config";
import { toResult } from "./ipc/to-result";
import { isVisibleOn, readWindowState, writeWindowState } from "./windows/window-state";

const config = parseDesktopConfig({
  issuer: "https://gateway.test/auth",
  apiEndpoint: "https://gateway.test/api",
  clientId: "solidaria-desktop",
  redirectUri: "http://127.0.0.1/callback",
});

describe("sign-in window rules", () => {
  it("captures only the registered redirect", () => {
    expect(isRedirect("http://127.0.0.1/callback?code=a&state=b", config.redirectUri)).toBe(true);
    expect(isRedirect("http://127.0.0.1:8097/callback", config.redirectUri)).toBe(false);
    expect(isRedirect("http://127.0.0.1/other", config.redirectUri)).toBe(false);
    expect(isRedirect("https://evil.test/callback", config.redirectUri)).toBe(false);
  });

  it("only navigates inside the authorization server", () => {
    expect(isAllowedNavigation("https://gateway.test/auth/activate", config.issuer)).toBe(true);
    expect(isAllowedNavigation("https://gateway.test.evil.test/auth", config.issuer)).toBe(false);
    expect(isAllowedNavigation("not a url", config.issuer)).toBe(false);
  });

  it("hands the redirect of the window to the auth client", async () => {
    const redirect = new URL("http://127.0.0.1/callback?code=a");
    const adapter = new ElectronPlatformAdapter(
      { open: async () => redirect },
      { read: async () => undefined, write: async () => {}, clear: async () => {} },
    );

    await adapter.openAuthorization(new URL("https://gateway.test/auth/oauth2/authorize"));

    await expect(adapter.receiveRedirect()).resolves.toBe(redirect);
    await expect(adapter.receiveRedirect()).rejects.toThrow();
  });
});

describe("session service", () => {
  it("opens one sign-in window at a time and allows a retry", async () => {
    const claims = { subject: "u-1" };
    const signIn = vi
      .fn()
      .mockRejectedValueOnce(new AuthError("sign_in_cancelled"))
      .mockResolvedValue(undefined);
    const client = { signIn, completeSignIn: async () => claims } as unknown as AuthClient;
    const focus = vi.fn();
    const service = new SessionService(client, focus);

    const first = service.signIn();
    expect(service.signIn()).toBe(first);
    expect(focus).toHaveBeenCalledOnce();
    await expect(first).rejects.toThrow();
    await expect(service.signIn()).resolves.toBe(claims);
  });
});

describe("desktop configuration", () => {
  it.each(["core-savings", "interest-and-contributions"])(
    "sends the %s calls to the savings gateway when there is one",
    (service) => {
      const split = parseDesktopConfig({
        ...config,
        savingsApiEndpoint: "https://savings.test/api/",
      });

      const own = `https://savings.test/api/savings/${service}/graphql`;
      expect(isAllowedRequest(split, own, "POST")).toBe(true);
      expect(
        isAllowedRequest(split, `${split.apiEndpoint}/savings/${service}/graphql`, "POST"),
      ).toBe(false);
    },
  );

  it("rejects a savings endpoint that is not a URL", () => {
    expect(() => parseDesktopConfig({ ...config, savingsApiEndpoint: "savings" })).toThrow();
  });

  it("builds each environment with the origins of the pipeline", () => {
    const qa = { SOLIDARIA_ENV: "qa", SOLIDARIA_PUBLIC_ORIGIN: "https://gateway.test" };
    expect(resolveEnvironment(qa).config.savingsApiEndpoint).toBe("https://gateway.test/api");
    expect(
      resolveEnvironment({ ...qa, SOLIDARIA_SAVINGS_ORIGIN: "https://savings.test/" }).config
        .savingsApiEndpoint,
    ).toBe("https://savings.test/api");
    expect(() =>
      resolveEnvironment({ ...qa, SOLIDARIA_SAVINGS_ORIGIN: "http://savings.test" }),
    ).toThrow(/https/);
  });
});

describe("window state", () => {
  const screens = [{ x: 0, y: 0, width: 1920, height: 1040 }];
  const bounds = { x: 100, y: 80, width: 1200, height: 800 };

  it("keeps the size and position between starts", () => {
    const folder = mkdtempSync(join(tmpdir(), "solidaria-window-"));
    const file = join(folder, "window-state.json");

    expect(readWindowState(file)).toBeUndefined();
    writeWindowState(file, { bounds, maximized: true });
    expect(readWindowState(file)).toEqual({ bounds, maximized: true });
    writeFileSync(file, "not json");
    expect(readWindowState(file)).toBeUndefined();
    rmSync(folder, { recursive: true, force: true });
  });

  it("forgets a position on a monitor that is gone", () => {
    expect(isVisibleOn(bounds, screens)).toBe(true);
    expect(isVisibleOn({ ...bounds, x: 3000 }, screens)).toBe(false);
  });
});

describe("api forwarder", () => {
  const graphql = "https://gateway.test/api/membership/member-management/graphql";

  it.each([
    graphql,
    "https://gateway.test/auth/staff/authenticator-resets",
    "https://gateway.test/auth/members/by-number/000007/activation-codes",
    "https://gateway.test/api/savings/core-savings/graphql",
    "https://gateway.test/api/savings/interest-and-contributions/graphql",
  ])("allows %s", (url) => {
    expect(isAllowedRequest(config, url, "POST")).toBe(true);
  });

  it.each([
    ["https://evil.test/api/membership/member-management/graphql", "POST"],
    ["https://gateway.test/auth/oauth2/token", "POST"],
    ["https://gateway.test/auth/sessions", "DELETE"],
    ["https://gateway.test/auth/members/by-number/1/../../sessions/activation-codes", "POST"],
    [`${graphql}?x=1`, "POST"],
    [graphql, "GET"],
  ])("rejects %s %s", (url, method) => {
    expect(isAllowedRequest(config, url, method)).toBe(false);
  });

  it("forwards without cookies and drops headers it does not know", async () => {
    const fetch = vi.fn(async () => new Response('{"data":{}}', { status: 200 }));
    const forward = createApiForwarder(config, fetch);

    const response = await forward({
      url: graphql,
      method: "POST",
      headers: { "content-type": "application/json", authorization: "Bearer forged", cookie: "a" },
      body: "{}",
    });

    expect(response).toMatchObject({ status: 200, body: '{"data":{}}' });
    expect(fetch).toHaveBeenCalledWith(
      graphql,
      expect.objectContaining({
        headers: { "content-type": "application/json" },
        credentials: "omit",
        redirect: "error",
      }),
    );
  });

  it("keeps the error code across IPC", async () => {
    const forward = createApiForwarder(config, vi.fn());
    const result = await toResult(() =>
      forward({ url: "https://evil.test/", method: "POST", headers: {} }),
    );

    expect(result).toMatchObject({ ok: false, error: { code: "FORBIDDEN" } });
  });
});
