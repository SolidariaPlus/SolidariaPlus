// Used by run.sh: places the collateral hold of a loan, or checks that a debit is denied (EXPECT_DENIED=true).
import { check } from "k6";
import grpc from "k6/net/grpc";

export const options = { vus: 1, iterations: 1, thresholds: { checks: ["rate==1.0"] } };

const client = new grpc.Client();
client.load(["../../../../contracts/proto"], "core_savings.proto");

export default function () {
  client.connect(__ENV.GRPC_ADDR, { plaintext: true });
  const denied = __ENV.EXPECT_DENIED === "true";
  const key = `${denied ? "denied" : "collateral"}-${Date.now()}`;
  const request = {
    metadata: { account_id: __ENV.ACCOUNT_ID, idempotency_key: key, actor_ref: "functional" },
    amount: { currency_code: "USD", minor_units: 100 },
    ...(denied ? { description_code: "ATM" } : { reason_code: `COLLATERAL:${__ENV.LOAN_ID}` }),
  };
  const response = client.invoke(
    `solidaria.savings.v1.CoreSavingsCommandService/${denied ? "DebitAccount" : "PlaceHold"}`,
    request,
    {
      metadata: {
        authorization: `Bearer ${__ENV.SERVICE_TOKEN}`,
        "x-user-token": __ENV.TOKEN,
      },
    },
  );
  check(response, {
    [`${denied ? "debit denied" : "hold placed"} (got ${response.status})`]: (r) =>
      r.status === (denied ? grpc.StatusPermissionDenied : grpc.StatusOK),
  });
  client.close();
}
