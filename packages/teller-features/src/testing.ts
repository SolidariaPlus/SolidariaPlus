import type {
  OpenSession,
  Page,
  Receipt,
  TellerApi,
  TellerTransaction,
} from "@solidariaplus/teller-api";
import { vi } from "vitest";

export function receiptFor(overrides: Partial<Receipt> = {}): Receipt {
  return {
    transactionId: "0193a1b2-0000-7000-8000-000000000301",
    folio: "001-000008",
    kind: "OPERATION",
    status: "COMPLETED",
    total: 3_500,
    items: [
      { purpose: "ORDINARY_CONTRIBUTION", amount: 2_000 },
      { purpose: "EXTRAORDINARY_CONTRIBUTION", amount: 1_500 },
    ],
    verificationCode: "9f3a5c1e",
    recordedAt: new Date("2026-12-29T15:42:00Z"),
    ...overrides,
  };
}

export function pageOf<T>(nodes: readonly T[], endCursor?: string): Page<T> {
  return { nodes, endCursor, hasNextPage: endCursor !== undefined };
}

export function sessionFor(overrides: Partial<OpenSession> = {}): OpenSession {
  return {
    sessionId: "0193a1b2-0000-7000-8000-00000000a3f9",
    stationId: "ST-01",
    businessDate: "2026-12-29",
    openedAt: new Date("2026-12-29T13:00:00Z"),
    openingCash: 200_000,
    received: 41_000,
    paidOut: 8_000,
    reversed: 0,
    cashOnHand: 233_000,
    unresolved: 0,
    singleOperationLimit: 200_000,
    ...overrides,
  };
}

export function transactionFor(overrides: Partial<TellerTransaction> = {}): TellerTransaction {
  return {
    receipt: receiptFor(),
    sessionId: sessionFor().sessionId,
    memberReference: "****0001",
    reversal: undefined,
    ...overrides,
  };
}

export function createFakeTellerApi() {
  return {
    getMyOpenSession: vi.fn<TellerApi["getMyOpenSession"]>(async () => sessionFor()),
    getOutstandingDues: vi.fn<TellerApi["getOutstandingDues"]>(async () => ({
      dues: [
        {
          dueId: "d-1",
          dueType: "ORDINARY",
          period: "2026-12",
          dueDate: "2026-12-15",
          outstanding: 2_000,
        },
        {
          dueId: "d-2",
          dueType: "EXTRAORDINARY",
          period: "ASM-2026/001",
          dueDate: "2099-12-31",
          outstanding: 1_500,
        },
      ],
      totalOutstanding: 3_500,
    })),
    recordDeposit: vi.fn<TellerApi["recordDeposit"]>(async () => receiptFor()),
    recordCollection: vi.fn<TellerApi["recordCollection"]>(async () => receiptFor()),
    recordWithdrawal: vi.fn<TellerApi["recordWithdrawal"]>(async () => receiptFor()),
    listTransactions: vi.fn<TellerApi["listTransactions"]>(async () => pageOf([transactionFor()])),
    listMyUnresolvedOperations: vi.fn<TellerApi["listMyUnresolvedOperations"]>(async () => []),
    resendOperation: vi.fn<TellerApi["resendOperation"]>(async () => receiptFor()),
    getSessionCashSummary: vi.fn<TellerApi["getSessionCashSummary"]>(async (sessionId) => ({
      sessionId,
      received: 41_000,
      paidOut: 8_000,
      reversed: 0,
      net: 33_000,
      transactions: 7,
      unresolved: 0,
    })),
    requestReversal: vi.fn<TellerApi["requestReversal"]>(async (transactionId, reason) => ({
      reversalId: "r-1",
      transactionId,
      status: "REQUESTED",
      reason,
      failedStep: undefined,
      requestedAt: new Date(),
    })),
    authorizeReversal: vi.fn<TellerApi["authorizeReversal"]>(async (reversalId) => ({
      reversalId,
      transactionId: receiptFor().transactionId,
      status: "COMPLETED",
      reason: "Wrong",
      failedStep: undefined,
      requestedAt: new Date(),
    })),
    getReceipt: vi.fn<TellerApi["getReceipt"]>(async () => receiptFor()),
    verifyReceipt: vi.fn<TellerApi["verifyReceipt"]>(async () => true),
    listMyReceipts: vi.fn<TellerApi["listMyReceipts"]>(async () => pageOf([receiptFor()])),
    issueWithdrawalCode: vi.fn<TellerApi["issueWithdrawalCode"]>(async () => ({
      code: "481027",
      expiresAt: new Date(Date.now() + 120_000),
    })),
  } satisfies TellerApi;
}
