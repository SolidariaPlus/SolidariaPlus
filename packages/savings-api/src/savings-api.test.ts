import { describe, expect, it, vi } from "vitest";
import { savingsErrorMessage } from "./errors.js";
import { createSavingsApi } from "./savings-api.js";

const account = {
  accountId: "a-1",
  status: "ACTIVE",
  currencyCode: "USD",
  openedAt: "2026-12-01T10:00:00Z",
  balance: 9000,
  availableBalance: 7000,
  heldBalance: 2000,
};

function apiAnswering(body: unknown) {
  const fetch = vi.fn(async () => new Response(JSON.stringify(body), { status: 200 }));
  return { fetch, api: createSavingsApi({ apiEndpoint: "https://app.test/api/", fetch }) };
}

describe("savings API", () => {
  it("reads the account of the signed-in member without cookies", async () => {
    const { api, fetch } = apiAnswering({ data: { mySavingsAccount: account } });

    await expect(api.getMyAccount()).resolves.toMatchObject({ availableBalance: 7000 });
    expect(fetch).toHaveBeenCalledWith(
      "https://app.test/api/savings/core-savings/graphql",
      expect.objectContaining({ credentials: "omit" }),
    );
  });

  it("reads a statement with its signed movements", async () => {
    const { api } = apiAnswering({
      data: {
        accountStatement: {
          openingBalance: 10000,
          closingBalance: 9000,
          movements: [
            {
              movementId: "m-1",
              type: "DEBIT",
              recordedAt: "2026-12-02T10:00:00Z",
              amount: -1000,
              descriptionCode: null,
            },
          ],
        },
      },
    });

    const statement = await api.getStatement("a-1", { from: "2026-12-01", to: "2026-12-31" });

    expect(statement.movements[0]).toMatchObject({ amount: -1000, descriptionCode: undefined });
  });

  it("explains in Spanish that the member has no account", async () => {
    const { api } = apiAnswering({
      errors: [{ message: "none", extensions: { code: "ACCOUNT_NOT_FOUND" } }],
    });

    const failure = await api.getAccountByMember("m").catch((error: unknown) => error);

    expect(savingsErrorMessage(failure)).toContain("No existe una cuenta");
  });

  it("rejects a rebuild that the service did not accept", async () => {
    const { api } = apiAnswering({
      data: {
        rebuildAccountProjection: { accepted: false, error: { code: "ACCOUNT_NOT_FOUND" } },
      },
    });

    await expect(api.rebuildAccount("a-1")).rejects.toMatchObject({ code: "ACCOUNT_NOT_FOUND" });
  });

  it("rejects amounts that are not whole cents", async () => {
    const { api } = apiAnswering({ data: { mySavingsAccount: { ...account, balance: 1.5 } } });

    await expect(api.getMyAccount()).rejects.toMatchObject({ code: "invalid_response" });
  });
});
