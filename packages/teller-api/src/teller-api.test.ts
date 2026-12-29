import { AuthError, type FetchLike } from "@solidariaplus/auth";
import { describe, expect, it, vi } from "vitest";
import { outcomeUnknown, TellerApiError, tellerErrorMessage } from "./errors.js";
import { operationLabel } from "./presentation.js";
import { createTellerApi } from "./teller-api.js";

const receipt = {
  transactionId: "t-1",
  folio: "001-000001",
  kind: "OPERATION",
  status: "COMPLETED",
  total: 500,
  items: [{ purpose: "ORDINARY_CONTRIBUTION", amount: 500 }],
  verificationCode: "abc",
  recordedAt: "2026-12-29T15:00:00Z",
};

function apiAnswering(body: unknown) {
  const fetch = vi.fn<FetchLike>(async () => {
    return new Response(JSON.stringify(body), { status: 200 });
  });
  const api = createTellerApi({ apiEndpoint: "https://app.test/api/", fetch });
  const sent = () => JSON.parse(String(fetch.mock.calls[0]?.[1]?.body)) as Record<string, unknown>;
  return { fetch, api, sent };
}

const failureOf = (promise: Promise<unknown>) => promise.catch((error: unknown) => error);

describe("teller API", () => {
  it("posts to the GraphQL path of MS-08 without cookies", async () => {
    const { api, fetch } = apiAnswering({ data: { myOpenSession: null } });

    await expect(api.getMyOpenSession()).resolves.toBeUndefined();
    expect(fetch).toHaveBeenCalledWith(
      "https://app.test/api/cash/teller-transactions/graphql",
      expect.objectContaining({ credentials: "omit" }),
    );
  });

  it("reads a receipt with its date", async () => {
    const { api, sent } = apiAnswering({ data: { recordCollection: receipt } });
    const input = {
      idempotencyKey: "k",
      memberId: "m",
      cashReceived: 500,
      items: [{ purpose: "ORDINARY_CONTRIBUTION", amount: 500 }],
    } as const;

    const recorded = await api.recordCollection(input);

    expect(recorded.recordedAt).toEqual(new Date("2026-12-29T15:00:00Z"));
    expect(recorded.folio).toBe("001-000001");
    expect(sent()["variables"]).toEqual({ input });
  });

  it("reads a page of operations with their reversal", async () => {
    const reversal = {
      reversalId: "r-1",
      transactionId: "t-1",
      status: "REQUESTED",
      reason: "Wrong",
      failedStep: null,
      requestedAt: "2026-12-29T16:00:00Z",
    };
    const { api } = apiAnswering({
      data: {
        transactions: {
          nodes: [{ receipt, sessionId: "s-1", memberReference: "****0001", reversal }],
          endCursor: null,
          hasNextPage: false,
        },
      },
    });

    const page = await api.listTransactions({ sessionId: "s-1" });

    expect(page.endCursor).toBeUndefined();
    expect(page.nodes[0]?.reversal).toMatchObject({ status: "REQUESTED", failedStep: undefined });
  });

  it("keeps the code and the transaction of a rejected operation", async () => {
    const { api } = apiAnswering({
      errors: [
        {
          message: "pending",
          extensions: { code: "TELLER_OPERATION_UNRESOLVED", transactionId: "t-9" },
        },
      ],
    });

    const failure = await failureOf(api.getReceipt("001-000001"));

    expect(failure).toMatchObject({ code: "TELLER_OPERATION_UNRESOLVED", transactionId: "t-9" });
    expect(outcomeUnknown(failure)).toBe(true);
  });

  it("reports an unreachable service and an answer it does not understand", async () => {
    const offline = createTellerApi({
      apiEndpoint: "https://app.test/api",
      fetch: async () => {
        throw new TypeError("offline");
      },
    });
    const { api } = apiAnswering({ data: { myReceipts: { nodes: "no" } } });

    await expect(failureOf(offline.listMyReceipts())).resolves.toMatchObject({
      code: "network_error",
    });
    await expect(failureOf(api.listMyReceipts())).resolves.toMatchObject({
      code: "invalid_response",
    });
  });

  it("lets the end of the session through", async () => {
    const ended = new AuthError("session_expired");
    const api = createTellerApi({
      apiEndpoint: "https://app.test/api",
      fetch: async () => {
        throw ended;
      },
    });

    const failure = await failureOf(api.listMyReceipts());

    expect(failure).toBe(ended);
    expect(outcomeUnknown(failure)).toBe(false);
  });

  it.each([
    "DEPENDENCY_UNAVAILABLE",
    "CONCURRENT_MODIFICATION",
    "network_error",
    "server_error",
    "invalid_response",
  ])("does not know the outcome after %s", (code) => {
    expect(outcomeUnknown(new TellerApiError(code))).toBe(true);
  });

  it.each(["INSUFFICIENT_FUNDS", "VALIDATION_FAILED", "TELLER_WITHDRAWAL_CODE_INVALID"])(
    "knows that %s recorded nothing",
    (code) => {
      expect(outcomeUnknown(new TellerApiError(code))).toBe(false);
    },
  );

  it("explains the errors in Spanish", () => {
    expect(tellerErrorMessage(new TellerApiError("TELLER_SESSION_NOT_OPEN"))).toBe(
      "No tienes una caja abierta.",
    );
    expect(tellerErrorMessage(new Error("x"))).toBe(
      "Ocurrió un error inesperado. Intenta de nuevo.",
    );
  });

  it.each([
    ["REVERSAL", ["SAVINGS_DEPOSIT"], "Reverso"],
    ["OPERATION", ["ORDINARY_CONTRIBUTION", "EXTRAORDINARY_CONTRIBUTION"], "Cobro de cuotas"],
    ["OPERATION", ["ORDINARY_CONTRIBUTION", "SAVINGS_DEPOSIT"], "Cobro y depósito"],
    ["OPERATION", ["SAVINGS_WITHDRAWAL"], "Retiro"],
    ["OPERATION", ["SAVINGS_DEPOSIT"], "Depósito"],
  ] as const)("names a %s of %j", (kind, purposes, label) => {
    const items = purposes.map((purpose) => ({ purpose, amount: 1 }));

    expect(
      operationLabel({
        transactionId: "t",
        folio: undefined,
        kind,
        status: "COMPLETED",
        total: items.length,
        items,
        verificationCode: undefined,
        recordedAt: new Date(),
      }),
    ).toBe(label);
  });
});
