import { claimsFor, testConfig } from "@solidariaplus/app-features/testing";
import { cleanup, configure, render, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { App } from "./App";
import { createFakeBridge } from "./test/fake-bridge";

configure({ asyncUtilTimeout: 10_000 });

afterEach(() => {
  cleanup();
  window.location.hash = "";
  localStorage.clear();
  sessionStorage.clear();
});

const SAVINGS_API = "https://savings.test/api";
const MS08 = `${SAVINGS_API}/cash/teller-transactions/graphql`;

function open(path: string, ...roles: string[]) {
  const bridge = createFakeBridge(claimsFor({ roles }));
  bridge.getConfig.mockResolvedValue({ ...testConfig, savingsApiEndpoint: SAVINGS_API });
  bridge.apiRequest.mockResolvedValue({
    ok: false,
    error: { code: "network_error", message: "offline" },
  });
  window.location.hash = `#${path}`;
  render(<App bridge={bridge} />);
  return bridge;
}

const calls = (bridge: ReturnType<typeof open>) =>
  bridge.apiRequest.mock.calls.map(([request]) => request).filter(({ url }) => url === MS08);
const menu = async () => within(await screen.findByRole("navigation", { name: "Principal" }));
const entries = async () =>
  (await menu()).getAllByRole("link").map((link) => link.textContent?.replace(/Ctrl \d$/, ""));

describe("desktop teller window (MS-08)", () => {
  it.each([
    ["TELLER", ["Ventanilla", "Operaciones", "Comprobantes"], ["Reversos", "Retirar"]],
    ["BOARD", ["Reversos", "Operaciones"], ["Ventanilla", "Retirar"]],
    ["MEMBER", ["Retirar", "Comprobantes"], ["Ventanilla", "Operaciones"]],
  ])("offers the %s its sections in the side menu", async (role, shown, hidden) => {
    open("/", role);

    const labels = await entries();

    expect(labels).toEqual(expect.arrayContaining(shown));
    for (const label of hidden) expect(labels).not.toContain(label);
  });

  it.each([
    ["/cash-window", "TELLER", "MyOpenSession"],
    ["/reversals", "BOARD", "Transactions"],
    ["/my-receipts", "MEMBER", "MyReceipts"],
  ])("reads %s from MS-08 on the savings gateway", async (path, role, query) => {
    const bridge = open(path, role);

    await screen.findByRole("heading", { level: 1 });

    await expect
      .poll(() =>
        calls(bridge)
          .map(({ body }) => body)
          .join(),
      )
      .toContain(query);
  });

  it("lets a member start a withdrawal from the balance panel", async () => {
    const bridge = open("/", "MEMBER");
    // The button sits on the balance panel, which needs the account.
    const account = {
      accountId: "a-1",
      status: "ACTIVE",
      currencyCode: "USD",
      openedAt: "2026-11-01T15:00:00Z",
      balance: 95_050,
      availableBalance: 95_050,
      heldBalance: 0,
    };
    bridge.apiRequest.mockResolvedValue({
      ok: true,
      value: {
        status: 200,
        statusText: "OK",
        headers: [["content-type", "application/json"]],
        body: JSON.stringify({ data: { mySavingsAccount: account } }),
      },
    });

    const link = await screen.findByRole("link", { name: "Retirar en ventanilla" });

    expect(link.getAttribute("href")).toBe("#/withdraw");
  });
});
