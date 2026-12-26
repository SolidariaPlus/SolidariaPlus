// Eligibility query of MS-01 under 100 000 requests: p95 of 100 ms or less (RNF-01-01, ADR-103).
//
//   k6 run -e BASE_URL=https://<api-id>.execute-api.us-west-2.amazonaws.com -e ORIGIN_VERIFY=<header> \
//          -e MEMBER_NUMBER=<number> -e MEMBER_PASSWORD=<password> -e MEMBER_ID=<member id> \
//          tests/load/member-eligibility.js
//
// A member may read its own eligibility. TOKEN replaces the sign-in. RATE and DURATION default to
// 150 req/s and 667 s (about 100 000 requests); use RATE=5 DURATION=1m for a quick check.
import { check } from "k6";
import http from "k6/http";
import { accessToken } from "./lib/auth.js";
import { arrivalRate, edgeHeaders, env } from "./lib/common.js";

export const options = arrivalRate({
  "http_req_duration{endpoint:eligibility}": [`p(95)<=${env("P95_MS", "100")}`],
});

const url = `${env("BASE_URL")}/api/membership/member-management/graphql`;
const body = JSON.stringify({
  query:
    "query($id: UUID!) { eligibility(memberId: $id) { canTransact canApplyForCredit canVote } }",
  variables: { id: env("MEMBER_ID") },
});

// Fails before the load starts if the credentials do not work.
export function setup() {
  return { token: accessToken() };
}

export default function (data) {
  const response = http.post(url, body, {
    headers: edgeHeaders({
      "Content-Type": "application/json",
      Authorization: `Bearer ${data.token}`,
    }),
    tags: { endpoint: "eligibility" },
  });
  check(response, {
    "answers the decision": (r) =>
      r.status === 200 && r.json("data.eligibility.canTransact") !== undefined,
  });
}
