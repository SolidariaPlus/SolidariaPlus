import {
  createGraphQLClient,
  GraphQLRequestError,
  isAuthError,
  trimTrailingSlash,
  type FetchLike,
} from "@solidariaplus/auth";
import { MemberApiError } from "./errors.js";
import {
  MEMBER_NUMBER_LENGTH,
  type Admission,
  type CandidateRegistration,
  type CertificateLink,
  type Exclusion,
  type Member,
  type MemberCounts,
  type MemberPage,
  type MemberQuery,
  type RegisteredCandidate,
} from "./models.js";
import {
  asList,
  asRecord,
  parseMember,
  requireBoolean,
  requireDate,
  requireNumber,
  requireString,
  type JsonRecord,
} from "./response-parsing.js";

export interface MemberManagementApi {
  listMembers(query?: MemberQuery): Promise<MemberPage>;
  countMembers(): Promise<MemberCounts>;
  getMember(memberId: string): Promise<Member>;
  getMyMembership(): Promise<Member>;
  registerCandidate(candidate: CandidateRegistration): Promise<RegisteredCandidate>;
  admitMember(admission: Admission): Promise<void>;
  rejectCandidate(memberId: string, reason: string): Promise<void>;
  suspendMember(memberId: string): Promise<void>;
  reinstateMember(memberId: string): Promise<void>;
  excludeMember(exclusion: Exclusion): Promise<void>;
  getCertificateLink(memberId: string): Promise<CertificateLink>;
}

export interface MemberManagementApiOptions {
  /** Base of the REST and GraphQL APIs, {@code apiEndpoint} of the runtime configuration. */
  readonly apiEndpoint: string;
  /** Adds the access token of MS-17. */
  readonly fetch: FetchLike;
}

export const DEFAULT_PAGE_SIZE = 20;

const MEMBER_FIELDS = `memberId memberNumber bondType status admissionDate certificateNumber registeredAt
  eligibility { canTransact canApplyForCredit canVote restrictions effectiveAt }`;

export function memberManagementEndpoint(apiEndpoint: string): string {
  return `${trimTrailingSlash(apiEndpoint)}/membership/member-management/graphql`;
}

export function createMemberManagementApi(
  options: MemberManagementApiOptions,
): MemberManagementApi {
  const client = createGraphQLClient({
    endpoint: memberManagementEndpoint(options.apiEndpoint),
    // MS-01 authenticates with the bearer token only and demands a CSRF token from any request that
    // carries a cookie, so the refresh cookie of the same origin must not travel with it.
    fetch: (input, init) => options.fetch(input, { ...init, credentials: "omit" }),
  });

  const run = async (query: string, variables: Record<string, unknown> = {}) => {
    try {
      return asRecord(await client.request<unknown>({ query, variables }));
    } catch (error) {
      throw toMemberError(error);
    }
  };

  const change = async (query: string, variables: Record<string, unknown>) => {
    await run(query, variables);
  };

  return {
    async listMembers(query = {}) {
      const data = await run(
        `query Members($filter: MemberFilter, $pagination: PaginationInput) {
          members(filter: $filter, pagination: $pagination) {
            totalCount
            pageInfo { hasNextPage endCursor }
            edges { node { ${MEMBER_FIELDS} } }
          }
        }`,
        {
          filter: {
            status: query.status,
            bondType: query.bondType,
            memberNumber: query.memberNumber
              ? query.memberNumber.padStart(MEMBER_NUMBER_LENGTH, "0")
              : undefined,
          },
          pagination: { first: query.first ?? DEFAULT_PAGE_SIZE, after: query.after },
        },
      );
      const connection = asRecord(data["members"]);
      const pageInfo = asRecord(connection["pageInfo"]);
      const endCursor = pageInfo["endCursor"];
      return {
        members: asList(connection["edges"]).map((edge) => parseMember(asRecord(edge)["node"])),
        totalCount: requireNumber(connection, "totalCount"),
        hasNextPage: requireBoolean(pageInfo, "hasNextPage"),
        endCursor: typeof endCursor === "string" ? endCursor : undefined,
      };
    },

    async countMembers() {
      const data = await run(
        `query MemberCounts {
          pending: members(filter: { status: PENDING }, pagination: { first: 1 }) { totalCount }
          active: members(filter: { status: ACTIVE }, pagination: { first: 1 }) { totalCount }
          suspended: members(filter: { status: SUSPENDED }, pagination: { first: 1 }) { totalCount }
        }`,
      );
      const count = (key: string) => requireNumber(asRecord(data[key]), "totalCount");
      return { pending: count("pending"), active: count("active"), suspended: count("suspended") };
    },

    async getMember(memberId) {
      const data = await run(
        `query Member($memberId: UUID!) { member(memberId: $memberId) { ${MEMBER_FIELDS} } }`,
        { memberId },
      );
      return parseMember(data["member"]);
    },

    async getMyMembership() {
      const data = await run(`query Me { me { ${MEMBER_FIELDS} } }`);
      return parseMember(data["me"]);
    },

    async registerCandidate(candidate) {
      const data = await run(
        `mutation RegisterCandidate($input: RegisterCandidateInput!) {
          registerCandidate(input: $input) { memberId memberNumber }
        }`,
        { input: candidate },
      );
      const record: JsonRecord = asRecord(data["registerCandidate"]);
      return {
        memberId: requireString(record, "memberId"),
        memberNumber: requireString(record, "memberNumber"),
      };
    },

    admitMember: (admission) =>
      change(
        `mutation AdmitMember($input: AdmitMemberInput!) { admitMember(input: $input) { memberId } }`,
        { input: admission },
      ),

    rejectCandidate: (memberId, reason) =>
      change(
        `mutation RejectCandidate($memberId: UUID!, $reason: String!) {
          rejectCandidate(memberId: $memberId, reason: $reason)
        }`,
        { memberId, reason },
      ),

    suspendMember: (memberId) =>
      change(
        `mutation SuspendMember($memberId: UUID!) { suspendMember(memberId: $memberId) { memberId } }`,
        { memberId },
      ),

    reinstateMember: (memberId) =>
      change(
        `mutation ReinstateMember($memberId: UUID!) {
          reinstateMember(memberId: $memberId) { memberId }
        }`,
        { memberId },
      ),

    excludeMember: ({ memberId, minutesNumber, minutesDate }) =>
      change(
        `mutation ExcludeMember($input: ExcludeMemberInput!) {
          excludeMember(input: $input) { memberId }
        }`,
        { input: { memberId, assemblyMinutes: { number: minutesNumber, date: minutesDate } } },
      ),

    async getCertificateLink(memberId) {
      const data = await run(
        `query Certificate($memberId: UUID!) {
          certificateDownload(memberId: $memberId) { downloadUrl expiresAt }
        }`,
        { memberId },
      );
      const record = asRecord(data["certificateDownload"]);
      return {
        downloadUrl: requireString(record, "downloadUrl"),
        expiresAt: requireDate(record, "expiresAt"),
      };
    },
  };
}

/** Errors that end the session pass through, so the application can ask to sign in again. */
function toMemberError(error: unknown): unknown {
  if (error instanceof MemberApiError) return error;
  if (error instanceof GraphQLRequestError) {
    const [first] = error.errors;
    const code = first?.extensions?.["code"];
    return new MemberApiError(
      typeof code === "string" ? code : "invalid_response",
      first?.message ?? error.message,
    );
  }
  if (isAuthError(error)) {
    if (error.requiresSignIn) return error;
    return new MemberApiError(error.status === 403 ? "FORBIDDEN" : error.code, error.message);
  }
  return new MemberApiError("network_error", error instanceof Error ? error.message : undefined);
}
