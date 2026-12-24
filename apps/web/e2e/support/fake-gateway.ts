// Stands in for the API Gateway: just enough of MS-17 and MS-01 to drive the web client.
import { createServer, type IncomingMessage, type ServerResponse } from "node:http";

export const GATEWAY_PORT = 5198;
// The session lives in a cookie, so every browser context starts signed out.
const SESSION_COOKIE = "fake-session";
const ALLOWED_REDIRECT_URI = "http://localhost:5173/callback";

const encode = (value: object) => Buffer.from(JSON.stringify(value)).toString("base64url");
const jwt = (payload: object) => `${encode({ alg: "none" })}.${encode(payload)}.signature`;

const member = {
  memberId: "0193a1b2-0000-7000-8000-000000000001",
  memberNumber: "000007",
  bondType: "FAMILY_GROUP",
  status: "ACTIVE",
  admissionDate: "2026-11-01",
  certificateNumber: "C-7",
  registeredAt: "2026-11-01T15:00:00Z",
  eligibility: {
    canTransact: true,
    canApplyForCredit: true,
    canVote: true,
    restrictions: [],
    effectiveAt: "2026-11-01T15:00:00Z",
  },
};

export async function startFakeGateway() {
  let nonce = "";
  let state = "";

  const reply = (response: ServerResponse, status: number, body?: object) => {
    response.writeHead(status, { "content-type": "application/json" });
    response.end(body ? JSON.stringify(body) : undefined);
  };

  const server = createServer((request: IncomingMessage, response) => {
    const url = new URL(request.url ?? "/", `http://127.0.0.1:${GATEWAY_PORT}`);

    if (url.pathname === "/auth/oauth2/authorize") {
      nonce = url.searchParams.get("nonce") ?? "";
      state = url.searchParams.get("state") ?? "";
      response.writeHead(200, { "content-type": "text/html; charset=utf-8" });
      response.end('<!doctype html><a href="/auth/login">Entrar</a>');
    } else if (url.pathname === "/auth/login") {
      const redirect = new URL(ALLOWED_REDIRECT_URI);
      redirect.searchParams.set("code", "code-1");
      redirect.searchParams.set("state", state);
      response.writeHead(302, {
        location: redirect.toString(),
        "set-cookie": `${SESSION_COOKIE}=1; Path=/; HttpOnly`,
      });
      response.end();
    } else if (url.pathname === "/auth/oauth2/token") {
      // A visitor without a session cannot refresh one.
      if (!request.headers.cookie?.includes(`${SESSION_COOKIE}=1`)) {
        reply(response, 400, { error: "invalid_grant" });
        return;
      }
      const now = Math.floor(Date.now() / 1000);
      reply(response, 200, {
        access_token: jwt({
          sub: "teller-1",
          roles: ["TELLER"],
          auth_time: now,
          exp: now + 600,
          sid: "s-1",
        }),
        id_token: jwt({ sub: "teller-1", nonce }),
        token_type: "Bearer",
        expires_in: 600,
      });
    } else if (url.pathname.startsWith("/auth/sessions")) {
      response.writeHead(204, { "set-cookie": `${SESSION_COOKIE}=; Path=/; Max-Age=0` });
      response.end();
    } else if (url.pathname === "/api/membership/member-management/graphql") {
      reply(response, 200, {
        data: {
          members: {
            totalCount: 1,
            pageInfo: { hasNextPage: false, endCursor: null },
            edges: [{ node: member }],
          },
        },
      });
    } else {
      reply(response, 404);
    }
  });

  await new Promise<void>((resolve) => server.listen(GATEWAY_PORT, "127.0.0.1", resolve));
  return {
    close: () => {
      server.closeAllConnections();
      return new Promise<void>((resolve) => server.close(() => resolve()));
    },
  };
}
