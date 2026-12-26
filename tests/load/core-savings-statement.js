// MS-03 GraphQL accountStatement under load: p95 of 300 ms or less (RNF-PERF-04, ADR-103, ADR-116).
//
// Deployed (QA-A2): the HTTP API of account A2 and the sign-in of MS-17 in A1.
//   k6 run -e BASE_URL=https://<a2-api-id>.execute-api.us-west-2.amazonaws.com -e ORIGIN_VERIFY=<header> \
//          -e AUTH_ORIGIN=https://<a1-api-id>.execute-api.us-west-2.amazonaws.com \
//          -e MEMBER_NUMBER=<number> -e MEMBER_PASSWORD=<password> -e ACCOUNT_ID=<account of that member> \
//          tests/load/core-savings-statement.js
// Localhost: -e BASE_URL=http://localhost:8083 -e GRAPHQL_PATH=/graphql -e TOKEN=<member token> -e ACCOUNT_ID=<uuid>
//
// A member reads only its own account, so ACCOUNT_ID must belong to the member that signs in. TOKEN replaces the
// sign-in. RATE and DURATION override the profile: PROFILE=L1 is the baseline (150 req/s), PROFILE=L2 is five times
// that (750 req/s). 5xx responses and GraphQL errors fail the run.
import { check } from "k6";
import http from "k6/http";
import { Counter } from "k6/metrics";
import { accessToken } from "./lib/auth.js";
import { edgeHeaders, env } from "./lib/common.js";

const PROFILES = { L1: { rate: 150 }, L2: { rate: 750 } };
const profile = PROFILES[env("PROFILE", "L1")];
if (!profile) {
  throw new Error("PROFILE must be L1 or L2");
}

export const options = {
  scenarios: {
    load: {
      executor: "constant-arrival-rate",
      rate: Number(env("RATE", String(profile.rate))),
      timeUnit: "1s",
      duration: env("DURATION", "300s"),
      preAllocatedVUs: Number(env("VUS", "100")),
      maxVUs: Number(env("MAX_VUS", "600")),
    },
  },
  thresholds: {
    "http_req_duration{endpoint:statement}": [`p(95)<=${env("P95_MS", "300")}`],
    unexpected_5xx: ["count==0"],
    http_req_failed: ["rate<0.01"],
    checks: ["rate>0.99"],
  },
};

const unexpected5xx = new Counter("unexpected_5xx");
// The ingress of the service answers under its own prefix in QA and Production; localhost uses /graphql
const url = `${env("BASE_URL")}${env("GRAPHQL_PATH", "/api/savings/core-savings/graphql")}`;
const body = JSON.stringify({
  query: `query($input: AccountStatementInput!) {
    accountStatement(input: $input) {
      openingBalance closingBalance
      movements { movementId recordedAt amount currencyCode descriptionCode }
      rn0215Disclosure { code required }
    }
  }`,
  variables: {
    input: {
      accountId: env("ACCOUNT_ID"),
      periodStart: env("PERIOD_START", "2026-12-01"),
      periodEnd: env("PERIOD_END", "2026-12-31"),
    },
  },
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
    tags: { endpoint: "statement" },
  });
  if (response.status >= 500) {
    unexpected5xx.add(1);
  }
  check(response, {
    "200 without GraphQL errors": (r) => r.status === 200 && !r.json("errors"),
    "statement returned": (r) => r.json("data.accountStatement.closingBalance") !== undefined,
    "statutory disclosure RN-02-15 present": (r) =>
      r.json("data.accountStatement.rn0215Disclosure.required") === true,
  });
}
