// Public endpoints of MS-17 under 100 000 requests. Sign-in is not in the load: hashing the password
// would measure the CPU, not the service (KAN-98). The member script signs in once per VU.
//
//   k6 run -e BASE_URL=https://<api-id>.execute-api.us-west-2.amazonaws.com -e ORIGIN_VERIFY=<header> \
//          tests/load/identity-access.js
import { check } from "k6";
import http from "k6/http";
import { arrivalRate, edgeHeaders, env, get } from "./lib/common.js";

const p95 = env("P95_MS", "200");
export const options = arrivalRate({
  "http_req_duration{endpoint:discovery}": [`p(95)<=${p95}`],
  "http_req_duration{endpoint:jwks}": [`p(95)<=${p95}`],
  "http_req_duration{endpoint:no-token}": [`p(95)<=${p95}`],
});

const base = `${env("BASE_URL")}/auth`;
const rejected = http.expectedStatuses(401);

export default function () {
  const dice = Math.random();
  if (dice < 0.45) {
    const r = get(`${base}/.well-known/openid-configuration`, "discovery");
    check(r, { "discovery 200": (x) => x.status === 200 });
  } else if (dice < 0.9) {
    const r = get(`${base}/oauth2/jwks`, "jwks");
    check(r, { "jwks 200": (x) => x.status === 200 && x.json("keys").length > 0 });
  } else {
    const r = http.del(`${base}/sessions/current`, null, {
      headers: edgeHeaders(),
      tags: { endpoint: "no-token" },
      responseCallback: rejected,
    });
    check(r, { "no token 401": (x) => x.status === 401 });
  }
}
