import {
  createGraphQLClient,
  GraphQLRequestError,
  isAuthError,
  trimTrailingSlash,
  type FetchLike,
} from "@solidariaplus/auth";
import { TellerApiError } from "./errors.js";
import type {
  CashInput,
  OpenSession,
  OutstandingDues,
  Page,
  Receipt,
  Reversal,
  SessionCashSummary,
  TellerTransaction,
  TransactionFilter,
  WithdrawalCode,
  WithdrawalInput,
} from "./models.js";
import {
  asRecord,
  flag,
  parseDues,
  parseOpenSession,
  parseReceipt,
  parseReceiptPage,
  parseReversal,
  parseSummary,
  parseTransactionPage,
  parseTransactions,
  parseWithdrawalCode,
} from "./response-parsing.js";

export interface TellerApi {
  /** Till of the signed-in teller; undefined when none is open. */
  getMyOpenSession(): Promise<OpenSession | undefined>;
  getOutstandingDues(memberId: string): Promise<OutstandingDues>;
  recordDeposit(input: CashInput): Promise<Receipt>;
  recordCollection(input: CashInput): Promise<Receipt>;
  recordWithdrawal(input: WithdrawalInput): Promise<Receipt>;
  listTransactions(filter: TransactionFilter, after?: string): Promise<Page<TellerTransaction>>;
  /** Own operations that MS-03 has not answered, from any till, oldest first. */
  listMyUnresolvedOperations(): Promise<readonly TellerTransaction[]>;
  resendOperation(transactionId: string): Promise<Receipt>;
  getSessionCashSummary(sessionId: string): Promise<SessionCashSummary>;
  requestReversal(transactionId: string, reason: string): Promise<Reversal>;
  authorizeReversal(reversalId: string): Promise<Reversal>;
  getReceipt(folio: string): Promise<Receipt>;
  verifyReceipt(folio: string, total: number, verificationCode: string): Promise<boolean>;
  /** Receipts of the signed-in member, newest first. */
  listMyReceipts(after?: string): Promise<Page<Receipt>>;
  issueWithdrawalCode(): Promise<WithdrawalCode>;
}

export interface TellerApiOptions {
  /** Base of the REST and GraphQL APIs, {@code apiEndpoint} of the runtime configuration. */
  readonly apiEndpoint: string;
  /** Adds the access token of MS-17. */
  readonly fetch: FetchLike;
}

const RECEIPT =
  "transactionId folio kind status total items { purpose amount } verificationCode recordedAt";
const REVERSAL = "reversalId transactionId status reason failedStep requestedAt";
const TRANSACTION = `receipt { ${RECEIPT} } sessionId memberReference reversal { ${REVERSAL} }`;

export function tellerEndpoint(apiEndpoint: string): string {
  return `${trimTrailingSlash(apiEndpoint)}/cash/teller-transactions/graphql`;
}

export function createTellerApi(options: TellerApiOptions): TellerApi {
  const client = createGraphQLClient({
    endpoint: tellerEndpoint(options.apiEndpoint),
    // Bearer token only: the refresh cookie of the same origin must not travel with it.
    fetch: (input, init) => options.fetch(input, { ...init, credentials: "omit" }),
  });

  const run = async (query: string, variables: Record<string, unknown> = {}) => {
    try {
      return asRecord(await client.request<unknown>({ query, variables }));
    } catch (error) {
      throw toTellerError(error);
    }
  };

  const record = async (name: string, inputType: string, input: unknown) => {
    const data = await run(
      `mutation Record($input: ${inputType}!) { ${name}(input: $input) { ${RECEIPT} } }`,
      { input },
    );
    return parseReceipt(data[name]);
  };

  return {
    async getMyOpenSession() {
      const data = await run(`query MyOpenSession {
        myOpenSession {
          sessionId stationId businessDate openedAt openingCash received paidOut reversed
          cashOnHand unresolved singleOperationLimit
        }
      }`);
      return data["myOpenSession"] === null ? undefined : parseOpenSession(data["myOpenSession"]);
    },

    async getOutstandingDues(memberId) {
      const data = await run(
        `query Dues($memberId: UUID!) {
          outstandingDues(memberId: $memberId) {
            dues { dueId dueType period dueDate outstanding } totalOutstanding
          }
        }`,
        { memberId },
      );
      return parseDues(data["outstandingDues"]);
    },

    recordDeposit: (input) => record("recordDeposit", "CashOperationInput", input),
    recordCollection: (input) => record("recordCollection", "CashOperationInput", input),
    recordWithdrawal: (input) => record("recordWithdrawal", "WithdrawalInput", input),

    async listTransactions(filter, after) {
      const data = await run(
        `query Transactions($filter: TransactionFilter!, $after: String) {
          transactions(filter: $filter, first: 100, after: $after) {
            nodes { ${TRANSACTION} }
            endCursor hasNextPage
          }
        }`,
        { filter, after },
      );
      return parseTransactionPage(data["transactions"]);
    },

    async listMyUnresolvedOperations() {
      const data = await run(`query MyUnresolved { myUnresolvedOperations { ${TRANSACTION} } }`);
      return parseTransactions(data["myUnresolvedOperations"]);
    },

    async resendOperation(transactionId) {
      const data = await run(
        `mutation Resend($transactionId: UUID!) {
          resendOperation(transactionId: $transactionId) { ${RECEIPT} }
        }`,
        { transactionId },
      );
      return parseReceipt(data["resendOperation"]);
    },

    async getSessionCashSummary(sessionId) {
      const data = await run(
        `query Summary($sessionId: UUID!) {
          sessionCashSummary(sessionId: $sessionId) {
            sessionId received paidOut reversed net transactions unresolved
          }
        }`,
        { sessionId },
      );
      return parseSummary(data["sessionCashSummary"]);
    },

    async requestReversal(transactionId, reason) {
      const data = await run(
        `mutation RequestReversal($transactionId: UUID!, $reason: String!) {
          requestReversal(transactionId: $transactionId, reason: $reason) { ${REVERSAL} }
        }`,
        { transactionId, reason },
      );
      return parseReversal(data["requestReversal"]);
    },

    async authorizeReversal(reversalId) {
      const data = await run(
        `mutation AuthorizeReversal($reversalId: UUID!) {
          authorizeReversal(reversalId: $reversalId) { ${REVERSAL} }
        }`,
        { reversalId },
      );
      return parseReversal(data["authorizeReversal"]);
    },

    async getReceipt(folio) {
      const data = await run(
        `query Receipt($folio: String!) { receipt(folio: $folio) { ${RECEIPT} } }`,
        { folio },
      );
      if (data["receipt"] === null) throw new TellerApiError("NOT_FOUND");
      return parseReceipt(data["receipt"]);
    },

    async verifyReceipt(folio, total, verificationCode) {
      const data = await run(
        `query Verify($folio: String!, $total: Cents!, $verificationCode: String!) {
          verifyReceipt(folio: $folio, total: $total, verificationCode: $verificationCode)
        }`,
        { folio, total, verificationCode },
      );
      return flag(data["verifyReceipt"]);
    },

    async listMyReceipts(after) {
      const data = await run(
        `query MyReceipts($after: String) {
          myReceipts(first: 20, after: $after) { nodes { ${RECEIPT} } endCursor hasNextPage }
        }`,
        { after },
      );
      return parseReceiptPage(data["myReceipts"]);
    },

    async issueWithdrawalCode() {
      const data = await run("mutation IssueCode { issueWithdrawalCode { code expiresAt } }");
      return parseWithdrawalCode(data["issueWithdrawalCode"]);
    },
  };
}

/** Errors that end the session pass through, so the application can ask to sign in again. */
function toTellerError(error: unknown): unknown {
  if (error instanceof TellerApiError) return error;
  if (error instanceof GraphQLRequestError) {
    const [first] = error.errors;
    const code = first?.extensions?.["code"];
    const transactionId = first?.extensions?.["transactionId"];
    return new TellerApiError(
      typeof code === "string" ? code : "invalid_response",
      first?.message,
      typeof transactionId === "string" ? transactionId : undefined,
    );
  }
  if (isAuthError(error)) {
    if (error.requiresSignIn) return error;
    return new TellerApiError(error.status === 403 ? "FORBIDDEN" : error.code, error.message);
  }
  return new TellerApiError("network_error", error instanceof Error ? error.message : undefined);
}
