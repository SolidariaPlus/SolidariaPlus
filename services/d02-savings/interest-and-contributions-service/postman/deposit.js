// Used by run.sh: the teller credits a savings account of MS-03 with the two tokens of MS-17.
import { check } from "k6";
import grpc from "k6/net/grpc";

export const options = { vus: 1, iterations: 1, thresholds: { checks: ["rate==1.0"] } };

const client = new grpc.Client();
client.load(["../../../../contracts/proto"], "core_savings.proto");

export default function () {
  client.connect(__ENV.GRPC_ADDR, { plaintext: true });
  const response = client.invoke(
    "solidaria.savings.v1.CoreSavingsCommandService/CreditAccount",
    {
      metadata: {
        account_id: __ENV.ACCOUNT_ID,
        idempotency_key: `e2e-${__ENV.ACCOUNT_ID}`,
        actor_ref: "functional",
      },
      amount: { currency_code: "USD", minor_units: Number(__ENV.AMOUNT_CENTS) },
      description_code: "COUNTER_DEPOSIT",
    },
    {
      metadata: {
        authorization: `Bearer ${__ENV.SERVICE_TOKEN}`,
        "x-user-token": __ENV.USER_TOKEN,
      },
    },
  );
  check(response, {
    [`deposit accepted (got ${response.status} ${JSON.stringify(response.error || response.message.error)})`]:
      (r) => r.status === grpc.StatusOK && !r.message.error,
  });
  client.close();
}
