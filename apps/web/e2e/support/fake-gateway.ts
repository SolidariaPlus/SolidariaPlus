// Stands in for the API Gateway: just enough of MS-17, MS-01, MS-03, MS-04 and MS-08 to drive the web client.
import { createServer, type IncomingMessage, type ServerResponse } from "node:http";

export const GATEWAY_PORT = 5198;
// The session lives in a cookie, so every browser context starts signed out.
const SESSION_COOKIE = "fake-session";
const ALLOWED_REDIRECT_URI = "http://localhost:5173/callback";

const encode = (value: object) => Buffer.from(JSON.stringify(value)).toString("base64url");
const jwt = (payload: object) => `${encode({ alg: "none" })}.${encode(payload)}.signature`;

const member = {
  memberId: "0193a1b2-0000-7000-8000-000000000001",
  memberNumber: "000007",
  bondType: "FAMILY_GROUP",
  status: "ACTIVE",
  admissionDate: "2026-11-01",
  certificateNumber: 7,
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
  accountId: "3f2a1c9e-0000-3000-8000-000000ab12cd",
  status: "ACTIVE",
  currencyCode: "USD",
  openedAt: "2026-11-01T15:00:00Z",
  balance: 125_050,
  availableBalance: 95_050,
  heldBalance: 30_000,
};

const movement = (id: number, type: string, amount: number, day: string, code: string) => ({
  movementId: `0193a1b2-0000-7000-8000-00000000010${id}`,
  type,
  recordedAt: `${day}T15:00:00Z`,
  amount,
  descriptionCode: code,
});

const statement = {
  openingBalance: 100_000,
  closingBalance: 125_050,
  movements: [
    movement(1, "CREDIT", 40_000, "2026-12-02", "TELLER_DEPOSIT"),
    movement(2, "DEBIT", -15_000, "2026-12-09", "TELLER_WITHDRAWAL"),
    movement(3, "INTEREST", 50, "2026-12-15", "MONTHLY_INTEREST"),
  ],
};

const dues = {
  dues: [
    {
      dueId: "0193a1b2-0000-7000-8000-000000000201",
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
  annualRate: 0.0365,
  effectiveFrom: "2025-11-01",
  setAt: "2025-10-15T15:00:00Z",
};

const isContributionsQuery = (query: string) =>
  /MyDues|MemberDues|Interest|ExtraordinaryDue/.test(query);

function contributionsData(query: string): object {
  if (query.includes("MyDues")) return { myDues: dues };
  if (query.includes("MemberDues")) return { dues };
  if (query.includes("interestReconciliation")) {
    return {
      interestReconciliation: {
        periodMonth: "2025-11",
        accrued: 500,
        credited: 500,
        difference: 0,
        tolerance: 2,
        withinTolerance: true,
      },
    };
  }
  return { interestRates: [rate] };
}

const isTellerQuery = (query: string) =>
  /query (MyOpenSession|Dues|Transactions|Summary|Receipt|Verify|MyReceipts)\b|mutation (Record|RequestReversal|AuthorizeReversal|IssueCode)\b/.test(
    query,
  );

const tellerReceipt = {
  transactionId: "0193a1b2-0000-7000-8000-000000000301",
  folio: "001-000008",
  kind: "OPERATION",
  status: "COMPLETED",
  total: 500,
  items: [{ purpose: "ORDINARY_CONTRIBUTION", amount: 500 }],
  verificationCode: "9f3a5c1e07bd44a29f3a5c1e07bd44a29f3a5c1e07bd44a29f3a5c1e07bde81c",
  recordedAt: new Date().toISOString(),
};

const tillSession = {
  sessionId: "0193a1b2-0000-7000-8000-00000000a3f9",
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
  reversalId: "0193a1b2-0000-7000-8000-000000000401",
  transactionId: tellerReceipt.transactionId,
  status: "REQUESTED",
  reason: "El valor se digitó mal en la ventanilla",
  failedStep: null,
  requestedAt: new Date().toISOString(),
};

const businessToday = () =>
  new Intl.DateTimeFormat("en-CA", { timeZone: "America/Guayaquil" }).format(new Date());

function tellerData(query: string, variables: Variables, role: string | undefined): object {
  const page = (nodes: object[]) => ({ nodes, endCursor: null, hasNextPage: false });
  if (query.includes("MyOpenSession")) return { myOpenSession: tillSession };
  if (query.includes("MyUnresolved")) return { myUnresolvedOperations: [] };
  if (query.includes("query Dues")) return { outstandingDues: dues };
  if (query.includes("mutation Record")) {
    const name = /record(Deposit|Collection|Withdrawal)/.exec(query)?.[0] ?? "recordDeposit";
    return { [name]: tellerReceipt };
  }
  if (query.includes("query Transactions")) {
    // Only today has operations, so the day before adds none.
    const otherDay =
      variables.filter?.businessDate && variables.filter.businessDate !== businessToday();
    const board = role === "BOARD";
    const row = {
      receipt: tellerReceipt,
      sessionId: tillSession.sessionId,
      memberReference: board ? member.memberId : "****0001",
      reversal: board ? reversal : null,
    };
    return { transactions: page(otherDay ? [] : [row]) };
  }
  if (query.includes("query Summary")) {
    return {
      sessionCashSummary: {
        sessionId: tillSession.sessionId,
        received: 41_000,
        paidOut: 8_000,
        reversed: 0,
        net: 33_000,
        transactions: 7,
        unresolved: 0,
      },
    };
  }
  if (query.includes("RequestReversal")) return { requestReversal: reversal };
  if (query.includes("AuthorizeReversal")) {
    return { authorizeReversal: { ...reversal, status: "COMPLETED" } };
  }
  if (query.includes("MyReceipts")) return { myReceipts: page([tellerReceipt]) };
  if (query.includes("query Verify")) return { verifyReceipt: true };
  if (query.includes("IssueCode")) {
    const expiresAt = new Date(Date.now() + 120_000).toISOString();
    return { issueWithdrawalCode: { code: "481027", expiresAt } };
  }
  return { receipt: tellerReceipt };
}

/** The session cookie carries the role that signed in; the teller is the default. */
function roleOf(request: IncomingMessage): string | undefined {
  return new RegExp(`${SESSION_COOKIE}=([A-Z_]+)`).exec(request.headers.cookie ?? "")?.[1];
}

interface Variables {
  readonly filter?: { readonly businessDate?: string };
}

/** MS-08 is called without cookies, so the role comes from the access token. */
function tokenRole(request: IncomingMessage): string | undefined {
  const payload = request.headers.authorization?.split(".")[1];
  if (!payload) return undefined;
  const claims = JSON.parse(Buffer.from(payload, "base64url").toString()) as { roles?: string[] };
  return claims.roles?.[0];
}

async function bodyOf(request: IncomingMessage) {
  let body = "";
  for await (const chunk of request) body += String(chunk);
  const { query = "", variables = {} } = JSON.parse(body || "{}") as {
    query?: string;
    variables?: Variables;
  };
  return { query, variables };
}

function membershipData(query: string): object {
  if (query.includes("query Me ")) return { me: member };
  if (query.includes("query Member(")) return { member };
  const count = { totalCount: 1 };
  if (query.includes("MemberCounts")) return { pending: count, active: count, suspended: count };
  return {
    members: {
      totalCount: 1,
      pageInfo: { hasNextPage: false, endCursor: null },
      edges: [{ node: member }],
    },
  };
}

function savingsData(query: string): object {
  if (query.includes("accountStatement")) return { accountStatement: statement };
  if (query.includes("mySavingsAccount")) return { mySavingsAccount: account };
  if (query.includes("rebuildAccountProjection")) {
    return { rebuildAccountProjection: { accepted: true, error: null } };
  }
  return { savingsAccountByMember: account };
}

export async function startFakeGateway() {
  let nonce = "";
  let state = "";

  const reply = (response: ServerResponse, status: number, body?: object) => {
    response.writeHead(status, { "content-type": "application/json" });
    response.end(body ? JSON.stringify(body) : undefined);
  };

  const server = createServer(async (request: IncomingMessage, response) => {
    const url = new URL(request.url ?? "/", `http://127.0.0.1:${GATEWAY_PORT}`);

    if (url.pathname === "/auth/oauth2/authorize") {
      nonce = url.searchParams.get("nonce") ?? "";
      state = url.searchParams.get("state") ?? "";
      response.writeHead(200, { "content-type": "text/html; charset=utf-8" });
      response.end(
        '<!doctype html><a href="/auth/login">Entrar</a> ' +
          '<a href="/auth/login?as=MEMBER">Soy socio</a> ' +
          '<a href="/auth/login?as=BOARD">Soy de la junta</a> ' +
          '<a href="/auth/login?as=ACCOUNTANT">Soy de contabilidad</a>',
      );
    } else if (url.pathname === "/auth/login") {
      const redirect = new URL(ALLOWED_REDIRECT_URI);
      redirect.searchParams.set("code", "code-1");
      redirect.searchParams.set("state", state);
      response.writeHead(302, {
        location: redirect.toString(),
        "set-cookie": `${SESSION_COOKIE}=${url.searchParams.get("as") ?? "TELLER"}; Path=/; HttpOnly`,
      });
      response.end();
    } else if (url.pathname === "/auth/oauth2/token") {
      // A visitor without a session cannot refresh one.
      const role = roleOf(request);
      if (!role) {
        reply(response, 400, { error: "invalid_grant" });
        return;
      }
      const now = Math.floor(Date.now() / 1000);
      reply(response, 200, {
        access_token: jwt({
          sub: `${role.toLowerCase()}-1`,
          roles: [role],
          ...(role === "MEMBER" ? { mid: member.memberId } : {}),
          auth_time: now,
          exp: now + 600,
          sid: "s-1",
        }),
        id_token: jwt({ sub: `${role.toLowerCase()}-1`, nonce }),
        token_type: "Bearer",
        expires_in: 600,
      });
    } else if (url.pathname.startsWith("/auth/sessions")) {
      response.writeHead(204, { "set-cookie": `${SESSION_COOKIE}=; Path=/; Max-Age=0` });
      response.end();
    } else if (url.pathname === "/api/membership/member-management/graphql") {
      reply(response, 200, { data: membershipData((await bodyOf(request)).query) });
    } else if (url.pathname === "/graphql") {
      // The dev server strips the prefix of MS-03, MS-04 and MS-08, like the local services.
      const { query, variables } = await bodyOf(request);
      const data = isTellerQuery(query)
        ? tellerData(query, variables, tokenRole(request))
        : isContributionsQuery(query)
          ? contributionsData(query)
          : savingsData(query);
      reply(response, 200, { data });
    } else {
      reply(response, 404);
    }
  });

  await new Promise<void>((resolve) => server.listen(GATEWAY_PORT, "127.0.0.1", resolve));
  return {
    close: () => {
      server.closeAllConnections();
      return new Promise<void>((resolve) => server.close(() => resolve()));
    },
  };
}
