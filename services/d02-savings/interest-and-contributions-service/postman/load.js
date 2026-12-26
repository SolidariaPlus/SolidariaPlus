// GetOutstandingDues under load: p95 of 200 ms or less (RF-04-11). The members are the ones run.sh seeds.
import { check } from "k6";
import grpc from "k6/net/grpc";

export const options = {
  scenarios: {
    load: {
      executor: "constant-arrival-rate",
      rate: Number(__ENV.RATE || 100),
      timeUnit: "1s",
      duration: __ENV.DURATION || "60s",
      preAllocatedVUs: 50,
      maxVUs: 300,
    },
  },
  thresholds: {
    grpc_req_duration: [`p(95)<=${__ENV.P95_MS || 200}`],
    checks: ["rate>0.99"],
  },
};

const client = new grpc.Client();
client.load(
  ["../../../../contracts/proto"],
  "solidariaplus/deposits/contributions/v1/interest_and_contributions.proto",
);
let connected = false;

export default function () {
  if (!connected) {
    client.connect(__ENV.GRPC_ADDR, { plaintext: true });
    connected = true;
  }
  const member = 1 + Math.floor(Math.random() * Number(__ENV.MEMBERS || 1000));
  const response = client.invoke(
    "solidariaplus.deposits.contributions.v1.ContributionsService/GetOutstandingDues",
    { member_id: `40000000-0000-4000-8000-${String(member).padStart(12, "0")}` },
    {
      metadata: {
        authorization: `Bearer ${__ENV.SERVICE_TOKEN}`,
        "x-user-token": __ENV.USER_TOKEN,
      },
    },
  );
  check(response, {
    "OK with dues": (r) => r.status === grpc.StatusOK && r.message.dues.length > 0,
  });
}
