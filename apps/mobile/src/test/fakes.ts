import { AuthError, type AuthClaims, type AuthClient } from "@solidariaplus/auth";
import type { ContributionsApi, MemberDues } from "@solidariaplus/contributions-api";
import type { Member, MemberManagementApi } from "@solidariaplus/member-api";
import type { Movement, SavingsAccount, SavingsApi } from "@solidariaplus/savings-api";
import type { Receipt, TellerApi } from "@solidariaplus/teller-api";
import type { MobileSession } from "../auth/create-session";

export function claims(roles: string[] = ["MEMBER"]): AuthClaims {
  return {
    subject: "subject",
    roles,
    functions: [],
    memberId: "member-id",
    expiresAt: undefined,
    authenticatedAt: undefined,
    authenticationMethods: [],
    sessionId: undefined,
  };
}

export function member(overrides: Partial<Member> = {}): Member {
  return {
    memberId: "member-id",
    memberNumber: "000042",
    bondType: "COMMON_EMPLOYER",
    status: "ACTIVE",
    admissionDate: "2026-03-05",
    certificateNumber: 17,
    registeredAt: new Date("2026-03-01T15:00:00Z"),
    eligibility: {
      canTransact: true,
      canApplyForCredit: false,
      canVote: true,
      restrictions: [],
      effectiveAt: new Date("2026-03-05T15:00:00Z"),
    },
    ...overrides,
  };
}

export const offline = () => new AuthError("network_error");

export function fakeSession(client: Partial<AuthClient> = {}) {
  let listener: ((next: AuthClaims | undefined) => void) | undefined;
  const session = {
    client: {
      restoreSession: jest.fn(async () => claims() as AuthClaims | undefined),
      signIn: jest.fn(async () => undefined),
      completeSignIn: jest.fn(async () => claims()),
      signOut: jest.fn(async () => undefined),
      isAuthenticated: jest.fn(() => true),
      subscribe: jest.fn((next: (value: AuthClaims | undefined) => void) => {
        listener = next;
        return () => undefined;
      }),
      ...client,
    } as unknown as jest.Mocked<AuthClient>,
    hasStoredSession: jest.fn(async (): Promise<boolean> => false),
    takeInitialRedirect: jest.fn(async (): Promise<boolean> => false),
    endBrowserSession: jest.fn(async () => undefined),
  } satisfies MobileSession;
  return { session, loseToken: () => listener?.(undefined) };
}

export function fakeMemberApi(api: Partial<MemberManagementApi> = {}) {
  return {
    getMyMembership: jest.fn(async () => member()),
    getCertificateLink: jest.fn(async () => ({
      downloadUrl: "https://files.example/certificate.pdf",
      expiresAt: new Date(Date.now() + 300_000),
    })),
    ...api,
  } as unknown as jest.Mocked<MemberManagementApi>;
}

export function savingsAccount(overrides: Partial<SavingsAccount> = {}): SavingsAccount {
  return {
    accountId: "account-abc123",
    status: "ACTIVE",
    currencyCode: "USD",
    openedAt: new Date("2026-03-05T15:00:00Z"),
    balance: 15000,
    availableBalance: 12000,
    heldBalance: 3000,
    ...overrides,
  };
}

const MOVEMENTS: readonly Movement[] = [
  {
    movementId: "movement-1",
    type: "CREDIT",
    recordedAt: new Date("2026-03-10T15:00:00Z"),
    amount: 7000,
    descriptionCode: "DEP-WINDOW",
  },
  {
    movementId: "movement-2",
    type: "DEBIT",
    recordedAt: new Date("2026-03-11T16:00:00Z"),
    amount: -2000,
    descriptionCode: undefined,
  },
];

export function fakeSavingsApi(api: Partial<SavingsApi> = {}) {
  return {
    getMyAccount: jest.fn(async () => savingsAccount()),
    getStatement: jest.fn(async () => ({
      openingBalance: 10000,
      closingBalance: 15000,
      movements: MOVEMENTS,
    })),
    ...api,
  } as unknown as jest.Mocked<SavingsApi>;
}

export function memberDues(overrides: Partial<MemberDues> = {}): MemberDues {
  return {
    dues: [
      {
        dueId: "due-1",
        type: "ORDINARY",
        period: "2026-01",
        dueDate: "2026-01-15",
        amount: 500,
        outstanding: 500,
        minutesNumber: undefined,
        minutesDate: undefined,
      },
      {
        dueId: "due-2",
        type: "EXTRAORDINARY",
        period: "ASM-2026/001",
        dueDate: "2099-02-15",
        amount: 1000,
        outstanding: 750,
        minutesNumber: "ASM-2026/001",
        minutesDate: "2026-01-10",
      },
    ],
    totalOutstanding: 1250,
    arrears: { inArrears: true, overdueDuesCount: 1, overdueAmount: 500, since: "2026-01-21" },
    ...overrides,
  };
}

export function fakeDuesApi(api: Partial<ContributionsApi> = {}) {
  return {
    getMyDues: jest.fn(async () => memberDues()),
    ...api,
  } as unknown as jest.Mocked<ContributionsApi>;
}

export function receipt(overrides: Partial<Receipt> = {}): Receipt {
  return {
    transactionId: "transaction-1",
    folio: "001-000008",
    kind: "OPERATION",
    status: "COMPLETED",
    total: 3500,
    items: [{ purpose: "ORDINARY_CONTRIBUTION", amount: 3500 }],
    verificationCode: "9f3a5c1e",
    recordedAt: new Date("2026-03-12T15:00:00Z"),
    ...overrides,
  };
}

const WITHDRAWAL = receipt({
  transactionId: "transaction-2",
  folio: "001-000009",
  total: 8000,
  items: [{ purpose: "SAVINGS_WITHDRAWAL", amount: 8000 }],
});

export function fakeTellerApi(api: Partial<TellerApi> = {}) {
  return {
    listMyReceipts: jest.fn(async () => ({
      nodes: [WITHDRAWAL, receipt()],
      endCursor: undefined,
      hasNextPage: false,
    })),
    verifyReceipt: jest.fn(async () => true),
    issueWithdrawalCode: jest.fn(async () => ({
      code: "481027",
      expiresAt: new Date(Date.now() + 120_000),
    })),
    ...api,
  } as unknown as jest.Mocked<TellerApi>;
}
