import {
  parseRuntimeConfig,
  type AuthClaims,
  type AuthClient,
  type AuthStateListener,
} from "@solidariaplus/auth";
import type { IdentityAccessApi } from "@solidariaplus/identity-api";
import type { Member, MemberManagementApi } from "@solidariaplus/member-api";
import { vi } from "vitest";

export const testConfig = parseRuntimeConfig({
  issuer: "https://app.test/auth",
  clientId: "solidaria-web",
  redirectUri: "https://app.test/callback",
  apiEndpoint: "https://app.test/api",
});

export function claimsFor(overrides: Partial<AuthClaims> = {}): AuthClaims {
  return {
    subject: "u-1",
    roles: ["TELLER"],
    functions: [],
    memberId: undefined,
    expiresAt: undefined,
    authenticatedAt: Date.parse("2026-11-28T13:02:00Z"),
    authenticationMethods: ["pwd", "otp", "mfa"],
    sessionId: "s-1",
    ...overrides,
  };
}

export function createFakeAuthClient(initialClaims?: AuthClaims, signedInClaims = claimsFor()) {
  let claims = initialClaims;
  const listeners = new Set<AuthStateListener>();
  const emit = (next: AuthClaims | undefined) => {
    claims = next;
    for (const listener of listeners) listener(next);
  };
  const client = {
    config: testConfig,
    fetch: vi.fn(),
    signIn: vi.fn(async () => undefined),
    completeSignIn: vi.fn(async () => {
      emit(signedInClaims);
      return signedInClaims;
    }),
    restoreSession: vi.fn(async () => claims),
    signOut: vi.fn<AuthClient["signOut"]>(async () => emit(undefined)),
    getAccessToken: vi.fn(async () => "token"),
    getClaims: () => claims,
    isAuthenticated: () => claims !== undefined,
    subscribe: (listener: AuthStateListener) => {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    expire: () => emit(undefined),
  } satisfies AuthClient & { expire(): void };
  return client;
}

export function createFakeIdentityApi() {
  return {
    issueActivationCode: vi.fn<IdentityAccessApi["issueActivationCode"]>(async (memberNumber) => ({
      activationCodeId: "c-1",
      memberId: "m-uuid",
      memberNumber,
      code: "K8M4P9X2",
      issuedAt: new Date("2026-11-28T15:15:00Z"),
      expiresAt: new Date("2026-12-01T15:15:00Z"),
    })),
    resetStaffAuthenticator: vi.fn<IdentityAccessApi["resetStaffAuthenticator"]>(async () => ({
      staffSubject: "s-9",
      resetAt: new Date("2026-11-28T15:15:00Z"),
      resetBySubject: "u-1",
      enrolmentDeadline: new Date("2026-11-29T15:15:00Z"),
      sessionsRevoked: 2,
    })),
  } satisfies IdentityAccessApi;
}

export function memberFor(overrides: Partial<Member> = {}): Member {
  return {
    memberId: "0193a1b2-0000-7000-8000-000000000001",
    memberNumber: "000007",
    bondType: "FAMILY_GROUP",
    status: "PENDING",
    admissionDate: undefined,
    certificateNumber: undefined,
    registeredAt: new Date("2026-11-28T15:15:00Z"),
    eligibility: {
      canTransact: false,
      canApplyForCredit: false,
      canVote: false,
      restrictions: ["PENDING"],
      effectiveAt: new Date("2026-11-28T15:15:00Z"),
    },
    ...overrides,
  };
}

export function createFakeMemberApi(member: Member = memberFor()) {
  return {
    listMembers: vi.fn<MemberManagementApi["listMembers"]>(async () => ({
      members: [member],
      totalCount: 1,
      hasNextPage: false,
      endCursor: undefined,
    })),
    countMembers: vi.fn<MemberManagementApi["countMembers"]>(async () => ({
      pending: 3,
      active: 12,
      suspended: 1,
    })),
    getMember: vi.fn<MemberManagementApi["getMember"]>(async () => member),
    getMyMembership: vi.fn<MemberManagementApi["getMyMembership"]>(async () => member),
    registerCandidate: vi.fn<MemberManagementApi["registerCandidate"]>(async () => ({
      memberId: member.memberId,
      memberNumber: member.memberNumber,
    })),
    admitMember: vi.fn<MemberManagementApi["admitMember"]>(async () => undefined),
    rejectCandidate: vi.fn<MemberManagementApi["rejectCandidate"]>(async () => undefined),
    suspendMember: vi.fn<MemberManagementApi["suspendMember"]>(async () => undefined),
    reinstateMember: vi.fn<MemberManagementApi["reinstateMember"]>(async () => undefined),
    excludeMember: vi.fn<MemberManagementApi["excludeMember"]>(async () => undefined),
    getCertificateLink: vi.fn<MemberManagementApi["getCertificateLink"]>(async () => ({
      downloadUrl: "https://files.test/certificate.pdf",
      expiresAt: new Date("2026-11-28T15:20:00Z"),
    })),
  } satisfies MemberManagementApi;
}
