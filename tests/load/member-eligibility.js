// Eligibility query against a deployed MS-01: p95 of 100 ms or less (RNF-01-01, ADR-103).
//
//   k6 run -e BASE_URL=https://<api-id>.execute-api.us-west-2.amazonaws.com -e TOKEN=<teller access token> \
//          -e MEMBER_ID=<member id> tests/load/member-eligibility.js
//
// VUS defaults to the baseline of 5 tellers; use VUS=25 DURATION=10m before a promotion.
import { check } from "k6";
import http from "k6/http";

for (const name of ["BASE_URL", "TOKEN", "MEMBER_ID"]) {
  if (!__ENV[name]) {
    throw new Error(`${name} is required`);
  }
}

export const options = {
  vus: Number(__ENV.VUS || 5),
  duration: __ENV.DURATION || "3m",
  thresholds: {
    http_req_duration: ["p(95)<=100"],
    checks: ["rate==1"],
  },
};

const url = `${__ENV.BASE_URL}/api/membership/member-management/graphql`;
const body = JSON.stringify({
  query:
    "query($id: UUID!) { eligibility(memberId: $id) { canTransact canApplyForCredit canVote } }",
  variables: { id: __ENV.MEMBER_ID },
});
const params = {
  headers: { "Content-Type": "application/json", Authorization: `Bearer ${__ENV.TOKEN}` },
};

export default function () {
  const response = http.post(url, body, params);
  check(response, {
    "answers the decision": (r) =>
      r.status === 200 && r.json("data.eligibility.canTransact") !== undefined,
  });
}
