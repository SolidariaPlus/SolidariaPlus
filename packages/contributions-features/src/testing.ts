import type { ContributionsApi, MemberDues } from "@solidariaplus/contributions-api";
import { vi } from "vitest";

export function duesFor(overrides: Partial<MemberDues> = {}): MemberDues {
  return {
    dues: [
      {
        dueId: "d-1",
        type: "ORDINARY",
        period: "2026-01",
        dueDate: "2026-01-15",
        amount: 500,
        outstanding: 500,
        minutesNumber: undefined,
        minutesDate: undefined,
      },
      {
        dueId: "d-2",
        type: "EXTRAORDINARY",
        period: "ASM-2026/001",
        dueDate: "2026-02-15",
        amount: 1_000,
        outstanding: 750,
        minutesNumber: "ASM-2026/001",
        minutesDate: "2026-01-10",
      },
    ],
    totalOutstanding: 1_250,
    arrears: { inArrears: true, overdueDuesCount: 2, overdueAmount: 1_250, since: "2026-01-21" },
    ...overrides,
  };
}

export function createFakeContributionsApi() {
  return {
    getMyDues: vi.fn<ContributionsApi["getMyDues"]>(async () => duesFor()),
    getMemberDues: vi.fn<ContributionsApi["getMemberDues"]>(async () => duesFor()),
    listInterestRates: vi.fn<ContributionsApi["listInterestRates"]>(async () => [
      {
        productCode: "SAVINGS",
        annualRate: "0.035",
        effectiveFrom: "2025-07-01",
        setAt: new Date("2025-06-15T15:00:00Z"),
      },
      {
        productCode: "SAVINGS",
        annualRate: "0.0365",
        effectiveFrom: "2025-11-01",
        setAt: new Date("2025-10-15T15:00:00Z"),
      },
    ]),
    setInterestRate: vi.fn<ContributionsApi["setInterestRate"]>(async (input) => ({
      ...input,
      setAt: new Date("2026-12-26T15:00:00Z"),
    })),
    issueExtraordinaryDue: vi.fn<ContributionsApi["issueExtraordinaryDue"]>(async () => ({
      issuedCount: 4,
      alreadyIssuedCount: 0,
    })),
    getInterestReconciliation: vi.fn<ContributionsApi["getInterestReconciliation"]>(
      async (periodMonth) => ({
        periodMonth,
        accrued: "500.4",
        credited: 500,
        difference: "-0.4",
        tolerance: "2",
        withinTolerance: true,
      }),
    ),
  } satisfies ContributionsApi;
}
