import {
  createGraphQLClient,
  GraphQLRequestError,
  isAuthError,
  trimTrailingSlash,
  type FetchLike,
} from "@solidariaplus/auth";
import { ContributionsApiError } from "./errors.js";
import type {
  ExtraordinaryDueInput,
  ExtraordinaryDueResult,
  InterestRate,
  InterestRateInput,
  InterestReconciliation,
  MemberDues,
} from "./models.js";
import {
  asRecord,
  parseIssueResult,
  parseMemberDues,
  parseRate,
  parseRates,
  parseReconciliation,
} from "./response-parsing.js";

/** Operations of contracts/graphql/interest-and-contributions.graphql. */
export interface ContributionsApi {
  /** Dues of the signed-in member. */
  getMyDues(): Promise<MemberDues>;
  getMemberDues(memberId: string): Promise<MemberDues>;
  listInterestRates(productCode: string): Promise<InterestRate[]>;
  setInterestRate(input: InterestRateInput): Promise<InterestRate>;
  issueExtraordinaryDue(input: ExtraordinaryDueInput): Promise<ExtraordinaryDueResult>;
  /** Accrued against credited interest of a YYYY-MM month. */
  getInterestReconciliation(periodMonth: string): Promise<InterestReconciliation>;
}

export interface ContributionsApiOptions {
  /** Base of the REST and GraphQL APIs, {@code apiEndpoint} of the runtime configuration. */
  readonly apiEndpoint: string;
  /** Adds the access token of MS-17. */
  readonly fetch: FetchLike;
}

const DUES_FIELDS = `
  dues { dueId dueType period dueDate amount outstanding minutesNumber minutesDate }
  totalOutstanding
  arrears { inArrears overdueDuesCount overdueAmount since }`;

const RATE_FIELDS = "productCode annualRate effectiveFrom setAt";

export function contributionsEndpoint(apiEndpoint: string): string {
  return `${trimTrailingSlash(apiEndpoint)}/savings/interest-and-contributions/graphql`;
}

export function createContributionsApi(options: ContributionsApiOptions): ContributionsApi {
  const client = createGraphQLClient({
    endpoint: contributionsEndpoint(options.apiEndpoint),
    // Bearer token only: the refresh cookie of the same origin must not travel with it.
    fetch: (input, init) => options.fetch(input, { ...init, credentials: "omit" }),
  });

  const run = async (query: string, variables: Record<string, unknown> = {}) => {
    try {
      return asRecord(await client.request<unknown>({ query, variables }));
    } catch (error) {
      throw toContributionsError(error);
    }
  };

  return {
    async getMyDues() {
      const data = await run(`query MyDues { myDues { ${DUES_FIELDS} } }`);
      return parseMemberDues(data["myDues"]);
    },

    async getMemberDues(memberId) {
      const data = await run(
        `query MemberDues($memberId: UUID!) { dues(memberId: $memberId) { ${DUES_FIELDS} } }`,
        { memberId },
      );
      return parseMemberDues(data["dues"]);
    },

    async listInterestRates(productCode) {
      const data = await run(
        `query InterestRates($productCode: String) {
          interestRates(productCode: $productCode) { ${RATE_FIELDS} }
        }`,
        { productCode },
      );
      return parseRates(data["interestRates"]);
    },

    async setInterestRate(input) {
      const data = await run(
        `mutation SetInterestRate($input: SetInterestRateInput!) {
          setInterestRate(input: $input) { ${RATE_FIELDS} }
        }`,
        { input },
      );
      return parseRate(data["setInterestRate"]);
    },

    async issueExtraordinaryDue(input) {
      const data = await run(
        `mutation IssueExtraordinaryDue($input: IssueExtraordinaryDueInput!) {
          issueExtraordinaryDue(input: $input) { issuedCount alreadyIssuedCount }
        }`,
        { input },
      );
      return parseIssueResult(data["issueExtraordinaryDue"]);
    },

    async getInterestReconciliation(periodMonth) {
      const data = await run(
        `query InterestReconciliation($periodMonth: String!) {
          interestReconciliation(periodMonth: $periodMonth) {
            periodMonth accrued credited difference tolerance withinTolerance
          }
        }`,
        { periodMonth },
      );
      return parseReconciliation(data["interestReconciliation"]);
    },
  };
}

/** Errors that end the session pass through, so the application can ask to sign in again. */
function toContributionsError(error: unknown): unknown {
  if (error instanceof ContributionsApiError) return error;
  if (error instanceof GraphQLRequestError) {
    const [first] = error.errors;
    const code = first?.extensions?.["code"];
    return new ContributionsApiError(
      typeof code === "string" ? code : "invalid_response",
      first?.message,
    );
  }
  if (isAuthError(error)) {
    if (error.requiresSignIn) return error;
    return new ContributionsApiError(
      error.status === 403 ? "FORBIDDEN" : error.code,
      error.message,
    );
  }
  return new ContributionsApiError(
    "network_error",
    error instanceof Error ? error.message : undefined,
  );
}
