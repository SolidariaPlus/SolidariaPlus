// MS-03 gRPC writes: CreditAccount and DebitAccount, p95 of 150 ms or less (RNF-03-01, ADR-103, ADR-116).
//
// The service needs two tokens (ADR-116): the one of the calling service in "authorization" (scope savings.command)
// and the one of the user in "x-user-token", which is also checked against the revoked sessions.
//   k6 run -e GRPC_ADDR=<host>:9090 -e ACCOUNT_ID=<uuid> -e PROFILE=L1 \
//          -e AUTH_ORIGIN=https://<a1-api-id>.execute-api.us-west-2.amazonaws.com \
//          -e M2M_CLIENT_ID=<id> -e M2M_CLIENT_SECRET=<secret> -e MEMBER_NUMBER=<n> -e MEMBER_PASSWORD=<p> \
//          tests/load/core-savings-grpc.js
// Localhost: -e SERVICE_TOKEN=<m2m token> -e TOKEN=<user token> -e PLAINTEXT=true (the tokens replace the sign-in).
//
// PROFILE=L1 is the baseline (150 req/s); PROFILE=L2 is five times that (750 req/s). RATE, DURATION and
// P95_MS override them. Every request carries a new idempotency key, so nothing is deduplicated. Credits and
// debits alternate with the same amount, so the balance of ACCOUNT_ID stays flat; it needs funds for the first
// debits (OPENING_CREDIT_CENTS is credited in setup). A call counts only if the movement comes back with an id;
// INTERNAL, UNAVAILABLE, UNKNOWN and DATA_LOSS fail the run.
import { check } from "k6";
import exec from "k6/execution";
import { Counter } from "k6/metrics";
import grpc from "k6/net/grpc";
import { accessToken, serviceToken } from "./lib/auth.js";
import { env, uuid } from "./lib/savings.js";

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
    "grpc_req_duration{rpc:credit}": [`p(95)<=${env("P95_MS", "150")}`],
    "grpc_req_duration{rpc:debit}": [`p(95)<=${env("P95_MS", "150")}`],
    unexpected_errors: ["count==0"],
    checks: ["rate>0.99"],
  },
};

const unexpectedErrors = new Counter("unexpected_errors");
const client = new grpc.Client();
client.load(["../../contracts/proto"], "core_savings.proto");

// ACCOUNT_IDS spreads the load: writes of one account are serialized, so 150 req/s need several accounts.
const accountIds = env("ACCOUNT_IDS", env("ACCOUNT_ID")).split(",");
const actor = env("ACTOR_REF", "k6-load");
const amountCents = Number(env("AMOUNT_CENTS", "100"));
const plaintext = env("PLAINTEXT", "false") === "true";
const SERVICE_SCOPE = env("SERVICE_SCOPE", "savings.command");
const UNEXPECTED = [
  grpc.StatusInternal,
  grpc.StatusUnavailable,
  grpc.StatusUnknown,
  grpc.StatusDataLoss,
];

// The user token comes from setup(); the service token is renewed before it expires.
const params = (rpc, userToken) => ({
  metadata: {
    authorization: `Bearer ${serviceToken(SERVICE_SCOPE)}`,
    "x-user-token": userToken,
  },
  tags: { rpc },
});

function request(cents, accountId) {
  return {
    metadata: { account_id: accountId, idempotency_key: uuid(), actor_ref: actor },
    amount: { currency_code: "USD", minor_units: cents },
    description_code: "LOAD_TEST",
  };
}

// Fails before the load starts if the credentials or the account do not work.
export function setup() {
  const token = accessToken();
  client.connect(env("GRPC_ADDR"), { plaintext });
  for (const accountId of accountIds) {
    const response = client.invoke(
      "solidaria.savings.v1.CoreSavingsCommandService/CreditAccount",
      request(Number(env("OPENING_CREDIT_CENTS", "500000")), accountId),
      params("setup", token),
    );
    if (response.status !== grpc.StatusOK) {
      client.close();
      throw new Error(
        `setup credit failed with status ${response.status}: ${JSON.stringify(response.error)}`,
      );
    }
  }
  client.close();
  return { token };
}

let connected = false;

export default function (data) {
  if (!connected) {
    client.connect(env("GRPC_ADDR"), { plaintext });
    connected = true;
  }
  // Counted over the whole test, not per VU, so every account gets the same share
  const iteration = exec.scenario.iterationInTest;
  const isCredit = iteration % 2 === 0;
  const rpc = isCredit ? "credit" : "debit";
  const method = isCredit ? "CreditAccount" : "DebitAccount";
  const response = client.invoke(
    `solidaria.savings.v1.CoreSavingsCommandService/${method}`,
    request(amountCents, accountIds[Math.floor(iteration / 2) % accountIds.length]),
    params(rpc, data.token),
  );
  if (UNEXPECTED.includes(response.status)) {
    unexpectedErrors.add(1);
  }
  check(response, {
    "status OK": (r) => r.status === grpc.StatusOK,
    "movement recorded": (r) =>
      !!(r.message && r.message.movement && r.message.movement.movementId),
  });
}
