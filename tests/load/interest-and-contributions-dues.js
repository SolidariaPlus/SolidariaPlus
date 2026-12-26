// MS-04 GraphQL myDues under load: p95 of 200 ms or less (RF-04-11).
//
// Deployed (QA-A2): the HTTP API of account A2 and the sign-in of MS-17 in A1.
//   k6 run -e BASE_URL=https://<a2-api> -e ORIGIN_VERIFY=<header> -e AUTH_ORIGIN=https://<a1-api> \
//          -e MEMBER_NUMBER=<number> -e MEMBER_PASSWORD=<password> tests/load/interest-and-contributions-dues.js
// Localhost: -e BASE_URL=http://localhost:8084 -e GRAPHQL_PATH=/graphql -e TOKEN=<member token>
import { check } from "k6";
import http from "k6/http";
import { accessToken } from "./lib/auth.js";
import { edgeHeaders, env } from "./lib/common.js";

export const options = {
  scenarios: {
    load: {
      executor: "constant-arrival-rate",
      rate: Number(env("RATE", "150")),
      timeUnit: "1s",
      duration: env("DURATION", "300s"),
      preAllocatedVUs: Number(env("VUS", "100")),
      maxVUs: Number(env("MAX_VUS", "600")),
    },
  },
  thresholds: {
    "http_req_duration{endpoint:dues}": [`p(95)<=${env("P95_MS", "200")}`],
    http_req_failed: ["rate<0.01"],
    checks: ["rate>0.99"],
  },
};

const url = `${env("BASE_URL")}${env("GRAPHQL_PATH", "/api/savings/interest-and-contributions/graphql")}`;
const body = JSON.stringify({ query: "{ myDues { totalOutstanding arrears { inArrears } } }" });

export function setup() {
  return { token: accessToken() };
}

export default function (data) {
  const response = http.post(url, body, {
    headers: edgeHeaders({
      "Content-Type": "application/json",
      Authorization: `Bearer ${data.token}`,
    }),
    tags: { endpoint: "dues" },
  });
  check(response, {
    "200 without GraphQL errors": (r) => r.status === 200 && !r.json("errors"),
    "dues returned": (r) => r.json("data.myDues.totalOutstanding") !== undefined,
  });
}
