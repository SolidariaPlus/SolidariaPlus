import type { Member, MemberManagementApi } from "@solidariaplus/member-api";
import { vi } from "vitest";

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
