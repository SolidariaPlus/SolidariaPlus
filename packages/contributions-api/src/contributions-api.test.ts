import type { FetchLike } from "@solidariaplus/auth";
import { describe, expect, it, vi } from "vitest";
import { createContributionsApi } from "./contributions-api.js";
import { ContributionsApiError, contributionsErrorMessage } from "./errors.js";

function apiAnswering(body: unknown) {
  const fetch = vi.fn<FetchLike>(
    async () =>
      new Response(JSON.stringify(body), { headers: { "content-type": "application/json" } }),
  );
  return { fetch, api: createContributionsApi({ apiEndpoint: "https://host/api/", fetch }) };
}

const sentBy = (fetch: ReturnType<typeof apiAnswering>["fetch"]) => {
  const [url, init] = fetch.mock.calls[0] as unknown as [unknown, RequestInit];
  return { url: String(url), init, body: JSON.parse(String(init.body)) };
};

const dues = {
  dues: [
    {
      dueId: "d-1",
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

describe("contributions API", () => {
  it("reads the member's own dues without sending cookies", async () => {
    const { api, fetch } = apiAnswering({ data: { myDues: dues } });

    const result = await api.getMyDues();

    expect(result.totalOutstanding).toBe(500);
    expect(result.dues[0]?.type).toBe("ORDINARY");
    expect(sentBy(fetch).url).toBe("https://host/api/savings/interest-and-contributions/graphql");
    expect(sentBy(fetch).init.credentials).toBe("omit");
  });

  it("asks for the dues of one member", async () => {
    const { api, fetch } = apiAnswering({ data: { dues } });

    await api.getMemberDues("m-1");

    expect(sentBy(fetch).body.variables).toEqual({ memberId: "m-1" });
  });

  it("keeps decimals as strings whether they arrive as text or numbers", async () => {
    const { api } = apiAnswering({
      data: {
        interestRates: [
          {
            productCode: "SAVINGS",
            annualRate: 0.0365,
            effectiveFrom: "2026-01-01",
            setAt: "2025-12-15T15:00:00Z",
          },
        ],
      },
    });

    const [rate] = await api.listInterestRates("SAVINGS");

    expect(rate?.annualRate).toBe("0.0365");
  });

  it("sends the mutations with their input", async () => {
    const { api, fetch } = apiAnswering({
      data: { issueExtraordinaryDue: { issuedCount: 4, alreadyIssuedCount: 0 } },
    });
    const input = {
      amount: 1000,
      dueDate: "2027-02-15",
      minutesNumber: "ASM-2026/014",
      minutesDate: "2026-12-01",
    };

    expect(await api.issueExtraordinaryDue(input)).toEqual({
      issuedCount: 4,
      alreadyIssuedCount: 0,
    });
    expect(sentBy(fetch).body.variables).toEqual({ input });
  });

  it("turns a GraphQL error into its code and a Spanish message", async () => {
    const { api } = apiAnswering({
      errors: [{ message: "too high", extensions: { code: "RATE_ABOVE_LEGAL_MAXIMUM" } }],
    });

    const failure = await api
      .setInterestRate({ productCode: "SAVINGS", annualRate: "0.5", effectiveFrom: "2027-01-01" })
      .catch((error: unknown) => error);

    expect(failure).toBeInstanceOf(ContributionsApiError);
    expect(contributionsErrorMessage(failure)).toBe("La tasa supera el máximo legal permitido.");
  });

  it("rejects an answer that does not follow the contract", async () => {
    const { api } = apiAnswering({ data: { interestReconciliation: { periodMonth: "2026-11" } } });

    await expect(api.getInterestReconciliation("2026-11")).rejects.toMatchObject({
      code: "invalid_response",
    });
  });

  it("reports a failed connection", async () => {
    const api = createContributionsApi({
      apiEndpoint: "https://host/api",
      fetch: async () => {
        throw new TypeError("offline");
      },
    });

    await expect(api.getMyDues()).rejects.toMatchObject({ code: "network_error" });
  });
});
