// @vitest-environment node

import { get } from "node:http";
import { describe, expect, it } from "vitest";
import { createLoopbackServer } from "./loopback-server.js";

function requestStatus(url: string): Promise<number> {
  return new Promise((resolve, reject) => {
    get(url, (response) => {
      response.resume();
      response.on("end", () => resolve(response.statusCode ?? 0));
    }).on("error", reject);
  });
}

describe("LoopbackServer", () => {
  it("passes the authorization response to the shared auth client", async () => {
    const server = createLoopbackServer();
    try {
      await server.start();
      const redirectUri = server.getRedirectUri();
      const callbackResult = server.waitForCallback();

      expect(await requestStatus(`${redirectUri}?code=auth-code&state=state-from-provider`)).toBe(
        200,
      );
      const callback = await callbackResult;
      expect(callback.pathname).toBe("/callback");
      expect(callback.searchParams.get("code")).toBe("auth-code");
      expect(callback.searchParams.get("state")).toBe("state-from-provider");
    } finally {
      server.close();
    }
  });

  it("does not consume unrelated loopback requests", async () => {
    const server = createLoopbackServer();
    try {
      await server.start();
      const redirectUri = server.getRedirectUri();
      const callbackResult = server.waitForCallback();

      expect(await requestStatus(`${redirectUri}/unexpected`)).toBe(404);
      expect(await requestStatus(`${redirectUri}?error=access_denied&state=expected`)).toBe(200);
      const callback = await callbackResult;
      expect(callback.searchParams.get("error")).toBe("access_denied");
    } finally {
      server.close();
    }
  });
});
