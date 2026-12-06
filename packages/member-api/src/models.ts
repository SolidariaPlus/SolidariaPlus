export const MEMBER_STATUSES = ["PENDING", "ACTIVE", "SUSPENDED", "EXCLUDED", "WITHDRAWN"] as const;

export const BOND_TYPES = [
  "SAME_GUILD_OR_INSTITUTION",
  "COMMON_EMPLOYER",
  "FAMILY_GROUP",
  "NEIGHBOURHOOD",
  "OTHER_COOPERATIVE_MEMBERSHIP",
] as const;

export const RESTRICTIONS = [
  "PENDING",
  "SUSPENDED",
  "EXCLUDED",
  "WITHDRAWN",
  "CONTRIBUTION_ARREARS",
  "CREDIT_DELINQUENCY",
  "SETTLEMENT_IN_PROGRESS",
] as const;

export type MemberStatus = (typeof MEMBER_STATUSES)[number];
export type BondType = (typeof BOND_TYPES)[number];
export type Restriction = (typeof RESTRICTIONS)[number];

/** Member numbers are assigned by MS-01 with this many digits, left padded with zeros. */
export const MEMBER_NUMBER_LENGTH = 6;

export interface Eligibility {
  readonly canTransact: boolean;
  readonly canApplyForCredit: boolean;
  readonly canVote: boolean;
  readonly restrictions: readonly Restriction[];
  readonly effectiveAt: Date;
}

/** The register view of MS-01; it carries no personal data. */
export interface Member {
  readonly memberId: string;
  readonly memberNumber: string;
  readonly bondType: BondType;
  readonly status: MemberStatus;
  /** Business date (YYYY-MM-DD) in America/Guayaquil. */
  readonly admissionDate: string | undefined;
  readonly certificateNumber: number | undefined;
  readonly registeredAt: Date;
  readonly eligibility: Eligibility;
}

export interface MemberPage {
  readonly members: readonly Member[];
  readonly totalCount: number;
  readonly hasNextPage: boolean;
  readonly endCursor: string | undefined;
}

export interface MemberQuery {
  readonly status?: MemberStatus;
  readonly bondType?: BondType;
  readonly memberNumber?: string;
  readonly after?: string;
  readonly first?: number;
}

export type MemberCounts = Readonly<Record<"pending" | "active" | "suspended", number>>;

export interface CandidateRegistration {
  readonly fullName: string;
  readonly identityNumber: string;
  readonly birthDate: string;
  readonly phone: string;
  readonly email: string;
  readonly address: string;
  readonly bondType: BondType;
  readonly bondEvidenceDescription: string;
}

export interface RegisteredCandidate {
  readonly memberId: string;
  readonly memberNumber: string;
}

export interface Admission {
  readonly memberId: string;
  readonly certificateNumber: number;
  readonly admissionDate: string;
}

export interface Exclusion {
  readonly memberId: string;
  readonly minutesNumber: string;
  readonly minutesDate: string;
}

export interface CertificateLink {
  readonly downloadUrl: string;
  readonly expiresAt: Date;
}
