import { AuthError, type FetchLike } from "@solidariaplus/auth";
import { describe, expect, it, vi } from "vitest";
import type { Receipt } from "./models.js";
import { outcomeUnknown, TellerApiError, tellerErrorMessage } from "./errors.js";
import { operationLabel, paysOut, secondsUntil, WITHDRAWAL_CODE_SECONDS } from "./presentation.js";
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

  it("reads the open till of the teller", async () => {
    const session = {
      sessionId: "s-1",
      stationId: "001",
      businessDate: "2026-12-29",
      openedAt: "2026-12-29T13:00:00Z",
      openingCash: 10_000,
      received: 500,
      paidOut: 0,
      reversed: 0,
      cashOnHand: 10_500,
      unresolved: 0,
      singleOperationLimit: 50_000,
    };
    const { api } = apiAnswering({ data: { myOpenSession: session } });

    await expect(api.getMyOpenSession()).resolves.toEqual({
      ...session,
      openedAt: new Date(session.openedAt),
    });
  });

  it("reads the outstanding dues of a member", async () => {
    const due = {
      dueId: "d-1",
      dueType: "ORDINARY",
      period: "2026-12",
      dueDate: "2026-12-31",
      outstanding: 500,
    };
    const { api, sent } = apiAnswering({
      data: { outstandingDues: { dues: [due], totalOutstanding: 500 } },
    });

    await expect(api.getOutstandingDues("m-1")).resolves.toEqual({
      dues: [due],
      totalOutstanding: 500,
    });
    expect(sent()["variables"]).toEqual({ memberId: "m-1" });
  });

  it("records a deposit and a withdrawal with their own mutations", async () => {
    const deposit = apiAnswering({ data: { recordDeposit: receipt } });
    const withdrawal = apiAnswering({ data: { recordWithdrawal: receipt } });

    await deposit.api.recordDeposit({
      idempotencyKey: "k",
      memberId: "m",
      cashReceived: 500,
      items: [{ purpose: "SAVINGS_DEPOSIT", amount: 500 }],
    });
    await withdrawal.api.recordWithdrawal({
      idempotencyKey: "k",
      memberId: "m",
      amount: 500,
      withdrawalCode: "123456",
    });

    expect(deposit.sent()["query"]).toContain("$input: CashOperationInput!");
    expect(withdrawal.sent()["query"]).toContain("$input: WithdrawalInput!");
  });

  it("reads the cash summary of a session", async () => {
    const summary = {
      sessionId: "s-1",
      received: 900,
      paidOut: 200,
      reversed: 100,
      net: 600,
      transactions: 3,
      unresolved: 0,
    };
    const { api } = apiAnswering({ data: { sessionCashSummary: summary } });

    await expect(api.getSessionCashSummary("s-1")).resolves.toEqual(summary);
  });

  it("requests and authorizes a reversal", async () => {
    const reversal = {
      reversalId: "r-1",
      transactionId: "t-1",
      status: "REQUESTED",
      reason: "Wrong",
      failedStep: "SAVINGS",
      requestedAt: "2026-12-29T16:00:00Z",
    };
    const request = apiAnswering({ data: { requestReversal: reversal } });
    const authorization = apiAnswering({ data: { authorizeReversal: reversal } });

    await expect(request.api.requestReversal("t-1", "Wrong")).resolves.toMatchObject({
      reversalId: "r-1",
      failedStep: "SAVINGS",
    });
    await authorization.api.authorizeReversal("r-1");

    expect(request.sent()["variables"]).toEqual({ transactionId: "t-1", reason: "Wrong" });
    expect(authorization.sent()["variables"]).toEqual({ reversalId: "r-1" });
  });

  it("reads a receipt by its folio and reports a folio that does not exist", async () => {
    const found = apiAnswering({ data: { receipt } });
    const missing = apiAnswering({ data: { receipt: null } });

    await expect(found.api.getReceipt("001-000001")).resolves.toMatchObject({ total: 500 });
    await expect(failureOf(missing.api.getReceipt("001-000009"))).resolves.toMatchObject({
      code: "NOT_FOUND",
    });
  });

  it("verifies a receipt against its code", async () => {
    const { api, sent } = apiAnswering({ data: { verifyReceipt: true } });

    await expect(api.verifyReceipt("001-000001", 500, "abc")).resolves.toBe(true);
    expect(sent()["variables"]).toEqual({
      folio: "001-000001",
      total: 500,
      verificationCode: "abc",
    });
  });

  it("reads the receipts of the member and issues a withdrawal code", async () => {
    const list = apiAnswering({
      data: { myReceipts: { nodes: [receipt], endCursor: "c-1", hasNextPage: true } },
    });
    const issue = apiAnswering({
      data: { issueWithdrawalCode: { code: "123456", expiresAt: "2026-12-29T16:02:00Z" } },
    });

    await expect(list.api.listMyReceipts("c-0")).resolves.toMatchObject({
      endCursor: "c-1",
      hasNextPage: true,
    });
    await expect(issue.api.issueWithdrawalCode()).resolves.toEqual({
      code: "123456",
      expiresAt: new Date("2026-12-29T16:02:00Z"),
    });
  });

  it("reports a refused role as forbidden", async () => {
    const api = createTellerApi({
      apiEndpoint: "https://app.test/api",
      fetch: async () => new Response("{}", { status: 403 }),
    });

    await expect(failureOf(api.listMyReceipts())).resolves.toMatchObject({ code: "FORBIDDEN" });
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

describe("unresolved operations", () => {
  const unanswered = { ...receipt, folio: null, status: "UNRESOLVED", verificationCode: null };

  it("lists those of the teller", async () => {
    const node = { receipt: unanswered, sessionId: "s-1", memberReference: "****0001" };
    const { api, sent } = apiAnswering({
      data: { myUnresolvedOperations: [{ ...node, reversal: null }] },
    });

    const [first] = await api.listMyUnresolvedOperations();

    expect(first?.receipt.status).toBe("UNRESOLVED");
    expect(first?.memberReference).toBe("****0001");
    expect(String(sent()["query"])).toContain("myUnresolvedOperations");
  });

  it("sends one again by its identifier", async () => {
    const { api, sent } = apiAnswering({ data: { resendOperation: receipt } });

    await expect(api.resendOperation("t-1")).resolves.toMatchObject({ folio: "001-000001" });
    expect(sent()["variables"]).toEqual({ transactionId: "t-1" });
  });
});

describe("shared presentation", () => {
  const withdrawal: Receipt = {
    transactionId: "t-2",
    folio: "001-000002",
    kind: "OPERATION",
    status: "COMPLETED",
    total: 500,
    items: [{ purpose: "SAVINGS_WITHDRAWAL", amount: 500 }],
    verificationCode: "abc",
    recordedAt: new Date(),
  };

  it("knows which receipts take money out", () => {
    expect(paysOut(withdrawal)).toBe(true);
    expect(paysOut({ ...withdrawal, kind: "REVERSAL" })).toBe(false);
  });

  it("counts the seconds of a code between zero and its life", () => {
    const now = Date.parse("2026-12-29T15:00:00Z");

    expect(secondsUntil(new Date(now + 30_400), now)).toBe(31);
    expect(secondsUntil(new Date(now + 900_000), now)).toBe(WITHDRAWAL_CODE_SECONDS);
    expect(secondsUntil(new Date(now - 1), now)).toBe(0);
    expect(secondsUntil(undefined, now)).toBe(0);
  });
});
