import {
  createGraphQLClient,
  GraphQLRequestError,
  isAuthError,
  trimTrailingSlash,
  type FetchLike,
} from "@solidariaplus/auth";
import { SavingsApiError } from "./errors.js";
import type { AccountStatement, SavingsAccount, StatementPeriod } from "./models.js";
import { asRecord, parseAccount, parseStatement } from "./response-parsing.js";

export interface SavingsApi {
  /** Account of the signed-in member. */
  getMyAccount(): Promise<SavingsAccount>;
  getAccountByMember(memberId: string): Promise<SavingsAccount>;
  getStatement(accountId: string, period: StatementPeriod): Promise<AccountStatement>;
  /** Rebuilds the balance from the recorded movements (board only). */
  rebuildAccount(accountId: string): Promise<void>;
}

export interface SavingsApiOptions {
  /** Base of the REST and GraphQL APIs, {@code apiEndpoint} of the runtime configuration. */
  readonly apiEndpoint: string;
  /** Adds the access token of MS-17. */
  readonly fetch: FetchLike;
}

const ACCOUNT_FIELDS =
  "accountId status currencyCode openedAt balance availableBalance heldBalance";

export function savingsEndpoint(apiEndpoint: string): string {
  return `${trimTrailingSlash(apiEndpoint)}/savings/core-savings/graphql`;
}

export function createSavingsApi(options: SavingsApiOptions): SavingsApi {
  const client = createGraphQLClient({
    endpoint: savingsEndpoint(options.apiEndpoint),
    // Bearer token only: the refresh cookie of the same origin must not travel with it.
    fetch: (input, init) => options.fetch(input, { ...init, credentials: "omit" }),
  });

  const run = async (query: string, variables: Record<string, unknown> = {}) => {
    try {
      return asRecord(await client.request<unknown>({ query, variables }));
    } catch (error) {
      throw toSavingsError(error);
    }
  };

  return {
    async getMyAccount() {
      const data = await run(`query MyAccount { mySavingsAccount { ${ACCOUNT_FIELDS} } }`);
      return parseAccount(data["mySavingsAccount"]);
    },

    async getAccountByMember(memberId) {
      const data = await run(
        `query AccountByMember($memberId: UUID!) {
          savingsAccountByMember(memberId: $memberId) { ${ACCOUNT_FIELDS} }
        }`,
        { memberId },
      );
      return parseAccount(data["savingsAccountByMember"]);
    },

    async getStatement(accountId, period) {
      const data = await run(
        `query Statement($input: AccountStatementInput!) {
          accountStatement(input: $input) {
            openingBalance closingBalance
            movements { movementId type recordedAt amount descriptionCode }
          }
        }`,
        { input: { accountId, periodStart: period.from, periodEnd: period.to } },
      );
      return parseStatement(data["accountStatement"]);
    },

    async rebuildAccount(accountId) {
      const data = await run(
        `mutation Rebuild($input: RebuildAccountProjectionInput!) {
          rebuildAccountProjection(input: $input) { accepted error { code } }
        }`,
        {
          input: {
            accountId,
            idempotencyKey: globalThis.crypto.randomUUID(),
            requestedAt: new Date().toISOString(),
          },
        },
      );
      const payload = asRecord(data["rebuildAccountProjection"]);
      if (payload["accepted"] === true) return;
      const code = payload["error"] ? asRecord(payload["error"])["code"] : undefined;
      throw new SavingsApiError(typeof code === "string" ? code : "invalid_response");
    },
  };
}

/** Errors that end the session pass through, so the application can ask to sign in again. */
function toSavingsError(error: unknown): unknown {
  if (error instanceof SavingsApiError) return error;
  if (error instanceof GraphQLRequestError) {
    const [first] = error.errors;
    const code = first?.extensions?.["code"];
    return new SavingsApiError(
      typeof code === "string" ? code : "invalid_response",
      first?.message,
    );
  }
  if (isAuthError(error)) {
    if (error.requiresSignIn) return error;
    return new SavingsApiError(error.status === 403 ? "FORBIDDEN" : error.code, error.message);
  }
  return new SavingsApiError("network_error", error instanceof Error ? error.message : undefined);
}
