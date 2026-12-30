// Stands in for the API Gateway: just enough of the services to drive the application.
import { createServer, type IncomingMessage, type ServerResponse } from "node:http";

const GATEWAY_PORT = 5199;
const ALLOWED_REDIRECT_URI = "http://127.0.0.1/callback";

const encode = (value: object) => Buffer.from(JSON.stringify(value)).toString("base64url");
const jwt = (payload: object) => `${encode({ alg: "none" })}.${encode(payload)}.signature`;

const member = {
  memberId: "0193a1b2-0000-7000-8000-000000000001",
  memberNumber: "000007",
  bondType: "FAMILY_GROUP",
  status: "ACTIVE",
  admissionDate: "2026-11-01",
  certificateNumber: "C-7",
  registeredAt: "2026-11-01T15:00:00Z",
  eligibility: {
    canTransact: true,
    canApplyForCredit: true,
    canVote: true,
    restrictions: [],
    effectiveAt: "2026-11-01T15:00:00Z",
  },
};

const account = {
  accountId: "0193a1b2-0000-7000-8000-0000000000aa",
  status: "ACTIVE",
  currencyCode: "USD",
  openedAt: "2026-11-01T15:00:00Z",
  balance: 95_050,
  availableBalance: 90_050,
  heldBalance: 5_000,
};

const accountStatement = {
  openingBalance: 0,
  closingBalance: 95_050,
  movements: [
    {
      movementId: "0193a1b2-0000-7000-8000-0000000000b1",
      type: "CREDIT",
      recordedAt: "2026-11-02T15:00:00Z",
      amount: 95_050,
      descriptionCode: null,
    },
  ],
};

const dues = {
  dues: [
    {
      dueId: "0193a1b2-0000-7000-8000-0000000000c1",
      dueType: "ORDINARY",
      period: "2026-12",
      dueDate: "2026-12-15",
      amount: 500,
      outstanding: 500,
      minutesNumber: null,
      minutesDate: null,
    },
  ],
  totalOutstanding: 500,
  arrears: { inArrears: false, overdueDuesCount: 0, overdueAmount: 0, since: null },
};

const rate = {
  productCode: "SAVINGS",
  annualRate: "0.0365",
  effectiveFrom: "2025-11-01",
  setAt: "2025-10-15T15:00:00Z",
};

const contributions = {
  myDues: dues,
  dues,
  interestRates: [rate],
  setInterestRate: rate,
  interestReconciliation: {
    periodMonth: "2025-11",
    accrued: "500",
    credited: 500,
    difference: "0",
    tolerance: "2",
    withinTolerance: true,
  },
};

const receipt = {
  transactionId: "0193a1b2-0000-7000-8000-0000000000d1",
  folio: "001-000008",
  kind: "OPERATION",
  status: "COMPLETED",
  total: 500,
  items: [{ purpose: "ORDINARY_CONTRIBUTION", amount: 500 }],
  verificationCode: "9f3a5c1e07bd44a29f3a5c1e07bd44a29f3a5c1e07bd44a29f3a5c1e07bde81c",
  recordedAt: "2026-12-29T15:00:00Z",
};

const tillSession = {
  sessionId: "0193a1b2-0000-7000-8000-0000000000d2",
  stationId: "ST-01",
  businessDate: "2026-12-29",
  openedAt: "2026-12-29T13:00:00Z",
  openingCash: 200_000,
  received: 41_000,
  paidOut: 8_000,
  reversed: 0,
  cashOnHand: 233_000,
  unresolved: 0,
  singleOperationLimit: 200_000,
};

const reversal = {
  reversalId: "0193a1b2-0000-7000-8000-0000000000d3",
  transactionId: receipt.transactionId,
  status: "REQUESTED",
  reason: "El valor se digitó mal en la ventanilla",
  failedStep: null,
  requestedAt: "2026-12-29T16:00:00Z",
};

/** Answers one MS-08 operation, chosen by its name in the document. */
function tellerData(query: string): object {
  const page = (nodes: object[]) => ({ nodes, endCursor: null, hasNextPage: false });
  const row = {
    receipt,
    sessionId: tillSession.sessionId,
    memberReference: member.memberId,
    reversal,
  };
  if (query.includes("MyOpenSession")) return { myOpenSession: tillSession };
  if (query.includes("MyUnresolved")) return { myUnresolvedOperations: [] };
  if (query.includes("query Dues")) return { outstandingDues: dues };
  if (query.includes("mutation Record")) {
    const name = /record(Deposit|Collection|Withdrawal)/.exec(query)?.[0] ?? "recordDeposit";
    return { [name]: receipt };
  }
  if (query.includes("query Transactions")) return { transactions: page([row]) };
  if (query.includes("query Summary")) {
    const { sessionId, received, paidOut, reversed, unresolved } = tillSession;
    const totals = { sessionId, received, paidOut, reversed, unresolved };
    return { sessionCashSummary: { ...totals, net: received - paidOut, transactions: 7 } };
  }
  if (query.includes("AuthorizeReversal")) {
    return { authorizeReversal: { ...reversal, status: "COMPLETED" } };
  }
  if (query.includes("MyReceipts")) return { myReceipts: page([receipt]) };
  if (query.includes("query Verify")) return { verifyReceipt: true };
  if (query.includes("IssueCode")) {
    const expiresAt = new Date(Date.now() + 120_000).toISOString();
    return { issueWithdrawalCode: { code: "481027", expiresAt } };
  }
  return { receipt };
}

async function readBody(request: IncomingMessage) {
  let body = "";
  for await (const chunk of request) body += chunk;
  return body;
}

export type FakeRole = "MEMBER" | "TELLER" | "BOARD" | "ACCOUNTANT";

export async function startFakeGateway() {
  const requests: { path: string; authorization: string | undefined }[] = [];
  let nonce = "";
  let state = "";
  let redirectUri = ALLOWED_REDIRECT_URI;
  let role = "TELLER";

  const reply = (response: ServerResponse, status: number, body?: object) => {
    response.writeHead(status, { "content-type": "application/json" });
    response.end(body ? JSON.stringify(body) : undefined);
  };

  const server = createServer((request: IncomingMessage, response) => {
    const url = new URL(request.url ?? "/", `http://127.0.0.1:${GATEWAY_PORT}`);
    requests.push({ path: url.pathname, authorization: request.headers.authorization });

    if (url.pathname === "/auth/oauth2/authorize") {
      nonce = url.searchParams.get("nonce") ?? "";
      state = url.searchParams.get("state") ?? "";
      redirectUri = url.searchParams.get("redirect_uri") ?? ALLOWED_REDIRECT_URI;
      response.writeHead(200, { "content-type": "text/html; charset=utf-8" });
      response.end('<!doctype html><a href="/auth/login">Entrar</a>');
    } else if (url.pathname === "/auth/login") {
      if (redirectUri !== ALLOWED_REDIRECT_URI) {
        reply(response, 400, { error: "invalid_redirect_uri" });
        return;
      }
      const redirect = new URL(ALLOWED_REDIRECT_URI);
      redirect.searchParams.set("code", "code-1");
      redirect.searchParams.set("state", state);
      response.writeHead(302, { location: redirect.toString() });
      response.end();
    } else if (url.pathname === "/auth/oauth2/token") {
      const now = Math.floor(Date.now() / 1000);
      reply(response, 200, {
        access_token: jwt({
          sub: "teller-1",
          roles: [role],
          ...(role === "MEMBER" ? { mid: member.memberId } : {}),
          auth_time: now,
          exp: now + 600,
          sid: "s-1",
        }),
        id_token: jwt({ sub: "teller-1", nonce }),
        refresh_token: "refresh-e2e-secret",
        token_type: "Bearer",
        expires_in: 600,
      });
    } else if (url.pathname.startsWith("/auth/sessions")) {
      reply(response, 204);
    } else if (url.pathname === "/api/membership/member-management/graphql") {
      reply(response, 200, {
        data: {
          member,
          me: member,
          members: {
            totalCount: 1,
            pageInfo: { hasNextPage: false, endCursor: null },
            edges: [{ node: member }],
          },
        },
      });
    } else if (url.pathname === "/api/savings/core-savings/graphql") {
      reply(response, 200, {
        data: { mySavingsAccount: account, savingsAccountByMember: account, accountStatement },
      });
    } else if (url.pathname === "/api/savings/interest-and-contributions/graphql") {
      void readBody(request).then((body) => {
        const { query } = JSON.parse(body) as { query: string };
        const data = Object.entries(contributions).find(([field]) =>
          new RegExp(`\\b${field}\\b\\s*[({]`).test(query),
        );
        reply(response, 200, { data: Object.fromEntries(data ? [data] : []) });
      });
    } else if (url.pathname === "/api/cash/teller-transactions/graphql") {
      void readBody(request).then((body) => {
        const { query } = JSON.parse(body) as { query: string };
        reply(response, 200, { data: tellerData(query) });
      });
    } else {
      reply(response, 404);
    }
  });

  await new Promise<void>((resolve) => server.listen(GATEWAY_PORT, "127.0.0.1", resolve));
  return {
    requests,
    signInAs: (next: FakeRole) => {
      role = next;
    },
    close: () => {
      server.closeAllConnections();
      return new Promise<void>((resolve) => server.close(() => resolve()));
    },
  };
}
