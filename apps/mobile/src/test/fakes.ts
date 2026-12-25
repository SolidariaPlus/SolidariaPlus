import { AuthError, type AuthClaims, type AuthClient } from "@solidariaplus/auth";
import type { Member, MemberManagementApi } from "@solidariaplus/member-api";
import type { Movement, SavingsAccount, SavingsApi } from "@solidariaplus/savings-api";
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

export const MOVEMENTS: readonly Movement[] = [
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
