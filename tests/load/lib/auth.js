// Member sign-in with PKCE, without a browser. A run signs in once, in setup(), and every VU shares that
// token: MS-17 admits 20 sign-in forms per minute and address. A run must end before the token expires (10 min).
import crypto from "k6/crypto";
import encoding from "k6/encoding";
import http from "k6/http";
import { edgeHeaders, env } from "./common.js";

const REFRESH_AFTER_MS = 8 * 60 * 1000;
let cached = { token: "", at: 0 };

function base64url(bytes) {
  return encoding.b64encode(bytes, "rawurl");
}

// MS-17 runs in account A1. Scripts of other slots (MS-03 in A2) set AUTH_ORIGIN to the public origin of A1.
function authOrigin() {
  return env("AUTH_ORIGIN", env("BASE_URL"));
}

function signIn() {
  const base = `${authOrigin()}/auth`;
  const clientId = env("CLIENT_ID", "solidaria-web");
  const redirectUri = env("REDIRECT_URI", `${authOrigin()}/callback`);
  const verifier = base64url(crypto.randomBytes(32));
  const challenge = base64url(crypto.sha256(verifier, "binary"));
  const state = base64url(crypto.randomBytes(16));
  const opts = (headers) => ({
    redirects: 0,
    headers: edgeHeaders({ Accept: "text/html", ...headers }),
    tags: { endpoint: "signin" },
  });

  http.get(
    `${base}/oauth2/authorize?response_type=code&client_id=${clientId}&redirect_uri=${encodeURIComponent(redirectUri)}` +
      `&scope=openid%20offline_access&state=${state}&code_challenge=${challenge}&code_challenge_method=S256`,
    opts(),
  );
  const page = http.get(`${base}/login`, opts());
  const csrf = (page.body || "").match(/name="_csrf"\s+value="([^"]+)"/);
  if (!csrf) {
    throw new Error("The sign-in page has no CSRF token");
  }
  const login = http.post(
    `${base}/login`,
    { username: env("MEMBER_NUMBER"), password: env("MEMBER_PASSWORD"), _csrf: csrf[1] },
    opts(),
  );
  const next = login.headers.Location || "";
  if (!next.includes("/oauth2/authorize")) {
    throw new Error(`Sign-in rejected: ${next || login.status}`);
  }
  const resumed = http.get(next.startsWith("/") ? `${authOrigin()}${next}` : next, opts());
  const code = (resumed.headers.Location || "").match(/[?&]code=([^&#]+)/);
  if (!code) {
    throw new Error("No authorization code");
  }
  const tokens = http.post(
    `${base}/oauth2/token`,
    {
      grant_type: "authorization_code",
      code: decodeURIComponent(code[1]),
      redirect_uri: redirectUri,
      client_id: clientId,
      code_verifier: verifier,
    },
    { headers: edgeHeaders(), tags: { endpoint: "signin" } },
  );
  if (tokens.status !== 200) {
    throw new Error(`Token exchange failed: ${tokens.status}`);
  }
  return tokens.json("access_token");
}

// TOKEN overrides the sign-in (for example a teller token obtained by hand).
export function accessToken() {
  if (__ENV.TOKEN) {
    return __ENV.TOKEN;
  }
  if (!cached.token || Date.now() - cached.at > REFRESH_AFTER_MS) {
    cached = { token: signIn(), at: Date.now() };
  }
  return cached.token;
}

let cachedService = { token: "", at: 0 };

// Token of a calling service (client credentials of the M2M client). SERVICE_TOKEN overrides it.
export function serviceToken(scope) {
  if (__ENV.SERVICE_TOKEN) {
    return __ENV.SERVICE_TOKEN;
  }
  if (!cachedService.token || Date.now() - cachedService.at > REFRESH_AFTER_MS) {
    const response = http.post(
      `${authOrigin()}/auth/oauth2/token`,
      { grant_type: "client_credentials", scope },
      {
        headers: edgeHeaders({
          Authorization: `Basic ${encoding.b64encode(`${env("M2M_CLIENT_ID")}:${env("M2M_CLIENT_SECRET")}`)}`,
        }),
        tags: { endpoint: "service-token" },
      },
    );
    if (response.status !== 200) {
      throw new Error(`Service token request failed: ${response.status}`);
    }
    cachedService = { token: response.json("access_token"), at: Date.now() };
  }
  return cachedService.token;
}
