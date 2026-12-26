// Functional checks of GetOutstandingDues (RF-04-11) and its two-token security. One iteration.
import { check } from "k6";
import grpc from "k6/net/grpc";

export const options = { vus: 1, iterations: 1, thresholds: { checks: ["rate==1.0"] } };

const client = new grpc.Client();
client.load(
  ["../../../../contracts/proto"],
  "solidariaplus/deposits/contributions/v1/interest_and_contributions.proto",
);

const METHOD = "solidariaplus.deposits.contributions.v1.ContributionsService/GetOutstandingDues";

export default function () {
  client.connect(__ENV.GRPC_ADDR, { plaintext: true });
  const call = (memberId, service = __ENV.SERVICE_TOKEN, user = __ENV.USER_TOKEN) =>
    client.invoke(
      METHOD,
      { member_id: memberId },
      {
        metadata: {
          ...(service && { authorization: `Bearer ${service}` }),
          ...(user && { "x-user-token": user }),
        },
      },
    );

  const found = call(__ENV.MEMBER_ID);
  check(found, {
    [`outstanding dues returned (got ${found.status})`]: (r) => r.status === grpc.StatusOK,
    "total matches the dues": (r) =>
      Number(r.message.totalOutstandingCents || 0) ===
      (r.message.dues || []).reduce((sum, due) => sum + Number(due.outstandingCents), 0),
    "total expected": (r) =>
      Number(r.message.totalOutstandingCents || 0) === Number(__ENV.EXPECTED_CENTS),
  });
  check(call("00000000-0000-4000-8000-000000000999"), {
    "unknown member is NOT_FOUND": (r) => r.status === grpc.StatusNotFound,
  });
  check(call("not-a-uuid"), {
    "invalid id is INVALID_ARGUMENT": (r) => r.status === grpc.StatusInvalidArgument,
  });
  check(call(__ENV.MEMBER_ID, __ENV.SERVICE_TOKEN, ""), {
    "user token required": (r) => r.status === grpc.StatusUnauthenticated,
  });
  check(call(__ENV.MEMBER_ID, ""), {
    "service token required": (r) => r.status === grpc.StatusUnauthenticated,
  });
  check(call(__ENV.MEMBER_ID, __ENV.USER_TOKEN), {
    "a user token is not a service token": (r) => r.status === grpc.StatusPermissionDenied,
  });
  client.close();
}
