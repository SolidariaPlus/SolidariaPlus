// Functional checks of the gRPC API (contracts/proto/core_savings.proto): happy paths, idempotency, business
// rejections and the two-token security (ADR-116). One iteration; any failed check fails the run.
import { check, group } from "k6";
import { randomBytes } from "k6/crypto";
import grpc from "k6/net/grpc";

export const options = { vus: 1, iterations: 1, thresholds: { checks: ["rate==1.0"] } };

const client = new grpc.Client();
client.load(["../../../../contracts/proto"], "core_savings.proto");

const account = __ENV.ACCOUNT_ID;
const serviceToken = __ENV.SERVICE_TOKEN;
const userToken = __ENV.TOKEN;
const COMMAND = "solidaria.savings.v1.CoreSavingsCommandService";
const QUERY = "solidaria.savings.v1.CoreSavingsQueryService";

function uuid() {
  const b = new Uint8Array(randomBytes(16));
  b[6] = (b[6] & 0x0f) | 0x40;
  b[8] = (b[8] & 0x3f) | 0x80;
  const h = Array.from(b, (x) => x.toString(16).padStart(2, "0")).join("");
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`;
}

const auth = (service = serviceToken, user = userToken) => ({
  metadata: {
    ...(service && { authorization: `Bearer ${service}` }),
    ...(user && { "x-user-token": user }),
  },
});

const metadata = (key = uuid(), accountId = account) => ({
  account_id: accountId,
  idempotency_key: key,
  actor_ref: "functional",
});

const money = (cents, currency = "USD") => ({ currency_code: currency, minor_units: cents });

function call(method, request, params = auth(), service = COMMAND) {
  return client.invoke(`${service}/${method}`, request, params);
}

function expectStatus(name, response, status) {
  check(response, { [`${name} (got ${response.status})`]: (r) => r.status === status });
}

function position(asOf) {
  const response = call(
    "GetSettlementPosition",
    asOf ? { account_id: account, as_of: asOf } : { account_id: account },
    auth(),
    QUERY,
  );
  expectStatus("settlement position OK", response, grpc.StatusOK);
  const p = response.message.position;
  return {
    asOf: p.asOf,
    available: Number(p.availableBalance.minorUnits || 0),
    held: Number(p.heldBalance.minorUnits || 0),
  };
}

export default function () {
  client.connect(__ENV.GRPC_ADDR, { plaintext: true });
  const start = position();

  group("credit and idempotency", () => {
    const key = uuid();
    const request = { metadata: metadata(key), amount: money(50000), description_code: "DEPOSIT" };
    const first = call("CreditAccount", request);
    expectStatus("credit OK", first, grpc.StatusOK);
    const again = call("CreditAccount", request);
    expectStatus("repeated credit OK", again, grpc.StatusOK);
    check(again, {
      "same movement for the same idempotency key": (r) =>
        r.message.movement.movementId === first.message.movement.movementId,
    });
    expectStatus(
      "same key with another amount is rejected",
      call("CreditAccount", { ...request, amount: money(1) }),
      grpc.StatusAlreadyExists,
    );
    const found = call("GetMovementByIdempotencyKey", { idempotency_key: key });
    expectStatus("movement lookup OK", found, grpc.StatusOK);
    check(found, {
      "lookup returns the movement": (r) =>
        r.message.movement.movementId === first.message.movement.movementId,
    });
  });

  group("debit and holds", () => {
    expectStatus(
      "debit OK",
      call("DebitAccount", { metadata: metadata(), amount: money(10000), description_code: "ATM" }),
      grpc.StatusOK,
    );
    const hold = call("PlaceHold", {
      metadata: metadata(),
      amount: money(15000),
      reason_code: "DISBURSEMENT",
    });
    expectStatus("hold OK", hold, grpc.StatusOK);
    const held = position();
    check(held, {
      "hold reduces the available balance": (p) =>
        p.held === start.held + 15000 && p.available === start.available + 25000,
    });
    // The instant of the server: the clock of the k6 container can differ
    check(position(held.asOf), {
      "position of this moment keeps the hold": (p) => p.held === held.held,
    });
    expectStatus(
      "debit above the available balance",
      call("DebitAccount", {
        metadata: metadata(),
        amount: money(held.available + 1),
        description_code: "ATM",
      }),
      grpc.StatusFailedPrecondition,
    );
    expectStatus(
      "release OK",
      call("ReleaseHold", { metadata: metadata(), hold_id: hold.message.hold.holdId }),
      grpc.StatusOK,
    );
    check(position(), {
      "release frees the money": (p) => p.available === start.available + 40000,
    });
  });

  group("validations", () => {
    const credit = (cents, extra = {}) => ({
      metadata: metadata(),
      amount: money(cents),
      description_code: "X",
      ...extra,
    });
    expectStatus("zero amount", call("CreditAccount", credit(0)), grpc.StatusInvalidArgument);
    expectStatus("negative amount", call("CreditAccount", credit(-5)), grpc.StatusInvalidArgument);
    expectStatus(
      "missing idempotency key",
      call("CreditAccount", credit(100, { metadata: metadata("") })),
      grpc.StatusInvalidArgument,
    );
    expectStatus(
      "account id that is not a UUID",
      call("CreditAccount", credit(100, { metadata: metadata(uuid(), "abc") })),
      grpc.StatusInvalidArgument,
    );
    expectStatus(
      "unknown account",
      call("CreditAccount", credit(100, { metadata: metadata(uuid(), uuid()) })),
      grpc.StatusNotFound,
    );
    expectStatus(
      "unknown hold reason",
      call("PlaceHold", { metadata: metadata(), amount: money(100), reason_code: "OTHER" }),
      grpc.StatusInvalidArgument,
    );
    expectStatus(
      "unknown idempotency key",
      call("GetMovementByIdempotencyKey", { idempotency_key: uuid() }),
      grpc.StatusNotFound,
    );
    expectStatus(
      "deposit above the prudential cap (N-04)",
      call("CreditAccount", credit(100000000)),
      grpc.StatusFailedPrecondition,
    );
  });

  group("security", () => {
    const request = { metadata: metadata(), amount: money(100), description_code: "X" };
    expectStatus(
      "no tokens",
      call("CreditAccount", request, auth(null, null)),
      grpc.StatusUnauthenticated,
    );
    expectStatus(
      "no user token",
      call("CreditAccount", request, auth(serviceToken, null)),
      grpc.StatusUnauthenticated,
    );
    expectStatus(
      "invalid service token",
      call("CreditAccount", request, auth("not-a-token")),
      grpc.StatusUnauthenticated,
    );
    expectStatus(
      "service token without the scope",
      call("CreditAccount", request, auth(userToken)),
      grpc.StatusPermissionDenied,
    );
  });

  client.close();
}
