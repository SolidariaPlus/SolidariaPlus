import { SavingsApiError, type SavingsApi, type SavingsAccount } from "@solidariaplus/savings-api";
import { vi } from "vitest";

export function accountFor(overrides: Partial<SavingsAccount> = {}): SavingsAccount {
  return {
    accountId: "3f2a1c9e-0000-3000-8000-000000ab12cd",
    status: "ACTIVE",
    currencyCode: "USD",
    openedAt: new Date("2026-11-01T15:00:00Z"),
    balance: 50_000,
    availableBalance: 20_000,
    heldBalance: 30_000,
    ...overrides,
  };
}

export function noAccount(): SavingsApiError {
  return new SavingsApiError("ACCOUNT_NOT_FOUND");
}

export function createFakeSavingsApi() {
  return {
    getMyAccount: vi.fn<SavingsApi["getMyAccount"]>(async () => accountFor()),
    getAccountByMember: vi.fn<SavingsApi["getAccountByMember"]>(async () => accountFor()),
    getStatement: vi.fn<SavingsApi["getStatement"]>(async () => ({
      openingBalance: 40_000,
      closingBalance: 50_000,
      movements: [
        {
          movementId: "mv-1",
          type: "CREDIT",
          recordedAt: new Date("2026-12-02T15:00:00Z"),
          amount: 15_000,
          descriptionCode: "TELLER_DEPOSIT",
        },
        {
          movementId: "mv-2",
          type: "DEBIT",
          recordedAt: new Date("2026-12-03T15:00:00Z"),
          amount: -5_000,
          descriptionCode: undefined,
        },
      ],
    })),
    rebuildAccount: vi.fn<SavingsApi["rebuildAccount"]>(async () => undefined),
  } satisfies SavingsApi;
}
