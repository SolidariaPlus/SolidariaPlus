// Stands in for the API Gateway: just enough of MS-17 and MS-01 to drive the application.
import { createServer, type IncomingMessage, type ServerResponse } from "node:http";

export const GATEWAY_PORT = 5199;
const ALLOWED_REDIRECT_URI = "http://127.0.0.1/callback";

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
  const requests: { path: string; authorization: string | undefined }[] = [];
  let nonce = "";
  let state = "";
  let redirectUri = ALLOWED_REDIRECT_URI;

  const reply = (response: ServerResponse, status: number, body?: object) => {
    response.writeHead(status, { "content-type": "application/json" });
    response.end(body ? JSON.stringify(body) : undefined);
  };

  const server = createServer((request: IncomingMessage, response) => {
    const url = new URL(request.url ?? "/", `http://127.0.0.1:${GATEWAY_PORT}`);
    requests.push({ path: url.pathname, authorization: request.headers.authorization });

    if (url.pathname === "/auth/oauth2/authorize") {
      nonce = url.searchParams.get("nonce") ?? "";
      state = url.searchParams.get("state") ?? "";
      redirectUri = url.searchParams.get("redirect_uri") ?? ALLOWED_REDIRECT_URI;
      response.writeHead(200, { "content-type": "text/html; charset=utf-8" });
      response.end('<!doctype html><a href="/auth/login">Entrar</a>');
    } else if (url.pathname === "/auth/login") {
      if (redirectUri !== ALLOWED_REDIRECT_URI) {
        reply(response, 400, { error: "invalid_redirect_uri" });
        return;
      }
      const redirect = new URL(ALLOWED_REDIRECT_URI);
      redirect.searchParams.set("code", "code-1");
      redirect.searchParams.set("state", state);
      response.writeHead(302, { location: redirect.toString() });
      response.end();
    } else if (url.pathname === "/auth/oauth2/token") {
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
        refresh_token: "refresh-e2e-secret",
        token_type: "Bearer",
        expires_in: 600,
      });
    } else if (url.pathname.startsWith("/auth/sessions")) {
      reply(response, 204);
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
    requests,
    close: () => {
      server.closeAllConnections();
      return new Promise<void>((resolve) => server.close(() => resolve()));
    },
  };
}
