// recordDeposit and recordWithdrawal under load: p95 of 400 ms and p99 of 800 ms (RNF-08-01). The baseline is five
// tellers; the test drives five times that. Each user withdraws what they deposit, so no balance or till runs out.
import { check, sleep } from "k6";
import http from "k6/http";

const LIMITS = [`p(95)<=${__ENV.P95_MS || 400}`, `p(99)<=${__ENV.P99_MS || 800}`];
const TOKENS = __ENV.TELLER_TOKENS.split(",");
const MEMBERS = __ENV.MEMBER_IDS.split(",");

export const options = {
  scenarios: {
    tellers: {
      executor: "constant-vus",
      vus: Number(__ENV.VUS || 25),
      duration: __ENV.DURATION || "60s",
    },
  },
  thresholds: {
    "http_req_duration{operation:recordDeposit}": LIMITS,
    "http_req_duration{operation:recordWithdrawal}": LIMITS,
    checks: ["rate>0.99"],
  },
};

function record(operation, type, input) {
  const response = http.post(
    `${__ENV.BASE_URL}/graphql`,
    JSON.stringify({
      query: `mutation($input: ${type}!) { ${operation}(input: $input) { status } }`,
      variables: { input: { idempotencyKey: crypto.randomUUID(), ...input } },
    }),
    {
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${TOKENS[__VU % TOKENS.length]}`,
      },
      tags: { operation },
    },
  );
  check(response, {
    [`${operation} completed`]: (r) => r.json(`data.${operation}.status`) === "COMPLETED",
  });
}

export default function () {
  const memberId = MEMBERS[__VU % MEMBERS.length];
  record("recordDeposit", "CashOperationInput", {
    memberId,
    cashReceived: 100,
    items: [{ purpose: "SAVINGS_DEPOSIT", amount: 100 }],
  });
  sleep(1);
  record("recordWithdrawal", "WithdrawalInput", {
    memberId,
    amount: 100,
    attestation: "Load test",
  });
  sleep(1);
}
