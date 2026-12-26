import { claimsFor, testConfig } from "@solidariaplus/app-features/testing";
import { cleanup, configure, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { App } from "./App";
import { createFakeBridge } from "./test/fake-bridge";

configure({ asyncUtilTimeout: 10_000 });

afterEach(() => {
  cleanup();
  window.location.hash = "";
  sessionStorage.clear();
});

const SAVINGS_API = "https://savings.test/api";
const MS04 = `${SAVINGS_API}/savings/interest-and-contributions/graphql`;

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
const rate = {
  productCode: "SAVINGS",
  annualRate: "0.0365",
  effectiveFrom: "2025-11-01",
  setAt: "2025-10-15T15:00:00Z",
};
const reconciliation = {
  periodMonth: "2026-11",
  accrued: "500.4",
  credited: 500,
  difference: "-0.4",
  tolerance: "2",
  withinTolerance: true,
};

/** Answers the MS-04 operations; every other request of the screen fails. */
function open(path: string, ...roles: string[]) {
  const bridge = createFakeBridge(claimsFor({ roles }));
  bridge.getConfig.mockResolvedValue({ ...testConfig, savingsApiEndpoint: SAVINGS_API });
  bridge.apiRequest.mockImplementation(async ({ url, body }) => {
    if (url !== MS04) return { ok: false, error: { code: "network_error", message: "offline" } };
    const { query } = JSON.parse(body ?? "{}") as { query: string };
    const data = {
      myDues: dues,
      dues,
      interestRates: [rate],
      setInterestRate: rate,
      interestReconciliation: reconciliation,
    };
    const field = Object.keys(data).find((name) => new RegExp(`\\b${name}\\b\\s*[({]`).test(query));
    return {
      ok: true,
      value: {
        status: 200,
        statusText: "OK",
        headers: [["content-type", "application/json"]],
        body: JSON.stringify({ data: { [field ?? ""]: data[field as keyof typeof data] } }),
      },
    };
  });
  window.location.hash = `#${path}`;
  render(<App bridge={bridge} />);
  return bridge;
}

const sent = (bridge: ReturnType<typeof open>) =>
  bridge.apiRequest.mock.calls.map(([request]) => request).filter(({ url }) => url === MS04);
const menu = () => screen.getByRole("navigation", { name: "Principal" });
const inMenu = (name: RegExp) => within(menu()).queryByRole("link", { name });

describe("desktop dues and interest (MS-04)", () => {
  it("shows a member their dues from the savings gateway", async () => {
    const bridge = open("/dues", "MEMBER");

    const table = await screen.findByRole("table", { name: "Cuotas pendientes" });

    expect(table.textContent).toContain("5,00");
    expect(sent(bridge)).toHaveLength(1);
    expect(inMenu(/Tasas de interés/)).toBeNull();
  });

  it("lets a teller look up dues and keeps them out of the rates", async () => {
    open("/interest-rates", "TELLER");

    await screen.findByRole("heading", { name: "No tienes acceso a esta sección" });
    expect(inMenu(/Cuotas de socios/)).not.toBeNull();
    expect(inMenu(/Tasas de interés/)).toBeNull();
  });

  it("asks the board to confirm before setting a rate", async () => {
    const bridge = open("/interest-rates", "BOARD");
    await screen.findByRole("table", { name: "Historial de tasas" });

    fireEvent.change(screen.getByLabelText("Tasa anual (%)"), { target: { value: "4" } });
    fireEvent.click(screen.getByRole("button", { name: "Revisar tasa" }));
    const dialog = await screen.findByRole("dialog", { name: "Confirmar la tasa" });
    expect(sent(bridge).some(({ body }) => body?.includes("setInterestRate"))).toBe(false);

    fireEvent.click(within(dialog).getByRole("button", { name: "Fijar tasa" }));

    await screen.findByText(/rige desde el/);
    expect(sent(bridge).some(({ body }) => body?.includes('"annualRate":"0.04"'))).toBe(true);
  });

  it("reconciles the month asked in the address", async () => {
    const bridge = open("/interest-reconciliation?month=2026-11", "ACCOUNTANT");

    await screen.findByText("Cuadra");
    expect(sent(bridge)[0]?.body).toContain("2026-11");
  });

  it("marks only the current section of the side menu", async () => {
    open("/dues/lookup", "MEMBER", "TELLER");
    await screen.findByRole("heading", { level: 1, name: "Cuotas de socios" });

    const current = within(menu())
      .getAllByRole("link")
      .filter((link) => link.getAttribute("aria-current") === "page");

    expect(current.map((link) => link.textContent)).toEqual([
      expect.stringContaining("Cuotas de socios"),
    ]);
  });
});
