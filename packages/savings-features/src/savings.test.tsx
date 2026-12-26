// @vitest-environment jsdom
import { ThemeProvider } from "@mui/material";
import {
  AuthProvider,
  ModuleProviders,
  protectedRoutes,
  type AppModule,
} from "@solidariaplus/app-features";
import { claimsFor, createFakeAuthClient } from "@solidariaplus/app-features/testing";
import { createMembersModule } from "@solidariaplus/members-features";
import { createFakeMemberApi } from "@solidariaplus/members-features/testing";
import { solidariaTheme } from "@solidariaplus/ui/theme";
import { cleanup, configure, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter, Routes } from "react-router";
import { afterEach, describe, expect, it } from "vitest";
import { createSavingsModule, MemberSavingsPanel } from "./module";
import { presetPeriods, periodFrom } from "./period";
import { createFakeSavingsApi, noAccount } from "./testing";

// The first render is slow when the whole monorepo is being checked at once.
configure({ asyncUtilTimeout: 10_000 });

afterEach(cleanup);

const MEMBER_ID = "0193a1b2-0000-7000-8000-000000000001";

function open(role: string, path: string, savingsApi = createFakeSavingsApi()) {
  const memberApi = createFakeMemberApi();
  const modules: AppModule[] = [
    createSavingsModule({ savingsApi, memberApi }),
    createMembersModule(memberApi, { MemberPanel: MemberSavingsPanel }),
  ];
  const client = createFakeAuthClient(claimsFor({ roles: [role] }));
  render(
    <ThemeProvider theme={solidariaTheme}>
      <AuthProvider client={client} sessionStorage={sessionStorage}>
        <ModuleProviders modules={modules}>
          <MemoryRouter initialEntries={[path]}>
            <Routes>{protectedRoutes({ sessionStorage, modules })}</Routes>
          </MemoryRouter>
        </ModuleProviders>
      </AuthProvider>
    </ThemeProvider>,
  );
  return { savingsApi, memberApi };
}

const text = (content: string) => content.replace(/\s/g, " ");

describe("savings screens", () => {
  it("shows a member the available and held balance of their account", async () => {
    open("MEMBER", "/member");

    const panel = await screen.findByRole("region", { name: "Saldo de la cuenta" });

    expect(text(panel.textContent ?? "")).toContain("200,00");
    expect(text(panel.textContent ?? "")).toContain("300,00");
    expect(screen.getByText(/no están cubiertos por el seguro de depósitos/)).toBeTruthy();
  });

  it("lists the statement with opening, running and closing balances", async () => {
    open("MEMBER", "/savings");

    const table = await screen.findByRole("table", { name: "Movimientos" });
    const rows = within(table)
      .getAllByRole("row")
      .map((row) => text(row.textContent ?? ""));

    expect(rows[1]).toMatch(/Saldo inicial.*400,00/);
    expect(rows[2]).toContain("550,00");
    expect(rows[3]).toContain("500,00");
    expect(rows[4]).toMatch(/Saldo final del periodo.*500,00/);
  });

  it("asks for the chosen period", async () => {
    const { savingsApi } = open("MEMBER", "/savings");
    await screen.findByRole("table", { name: "Movimientos" });

    fireEvent.click(screen.getByRole("button", { name: "Mes anterior" }));

    const [, previous] = presetPeriods();
    await screen.findByRole("table", { name: "Movimientos" });
    expect(savingsApi.getStatement).toHaveBeenLastCalledWith(expect.any(String), {
      from: previous?.from,
      to: previous?.to,
    });
  });

  it("tells a teller when the member has no account yet", async () => {
    const savingsApi = createFakeSavingsApi();
    savingsApi.getAccountByMember.mockRejectedValue(noAccount());

    open("TELLER", `/members/${MEMBER_ID}/savings`, savingsApi);

    expect(await screen.findByText("Todavía no hay una cuenta de ahorros")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Reconstruir saldo" })).toBeNull();
  });

  it("lets only the board rebuild a balance, and reports the match", async () => {
    const { savingsApi } = open("BOARD", `/members/${MEMBER_ID}/savings`);

    fireEvent.click(await screen.findByRole("button", { name: "Reconstruir saldo" }));

    expect(await screen.findByText(/El saldo reconstruido coincide/)).toBeTruthy();
    expect(savingsApi.rebuildAccount).toHaveBeenCalledOnce();
  });

  it("keeps a teller away from the rebuild", async () => {
    open("TELLER", `/members/${MEMBER_ID}/savings`);

    await screen.findByRole("table", { name: "Movimientos" });

    expect(screen.queryByRole("button", { name: "Reconstruir saldo" })).toBeNull();
  });

  it("does not let an accountant into any account", async () => {
    open("ACCOUNTANT", `/members/${MEMBER_ID}/savings`);

    expect(await screen.findByText("No tienes acceso a esta sección")).toBeTruthy();
  });

  it("opens the account of a member from their number", async () => {
    const { memberApi, savingsApi } = open("TELLER", "/savings/lookup");

    fireEvent.change(await screen.findByLabelText("Número de socio"), { target: { value: "7" } });
    fireEvent.click(screen.getByRole("button", { name: "Ver cuenta" }));

    expect(await screen.findByRole("region", { name: "Saldo de la cuenta" })).toBeTruthy();
    expect(memberApi.listMembers).toHaveBeenCalledWith({ memberNumber: "7" });
    expect(savingsApi.getAccountByMember).toHaveBeenCalled();
  });

  it("paints a screen already seen without a loading state when coming back", async () => {
    open("MEMBER", "/member");
    await screen.findByRole("region", { name: "Saldo de la cuenta" });

    fireEvent.click(screen.getByRole("link", { name: "Mi cuenta" }));
    await screen.findByRole("table", { name: "Movimientos" });
    fireEvent.click(screen.getByRole("link", { name: "Inicio" }));

    // Synchronous: the cached balance is there in the first frame.
    expect(screen.getByRole("region", { name: "Saldo de la cuenta" })).toBeTruthy();
  });
});

describe("statement period", () => {
  it("builds the calendar presets", () => {
    expect(presetPeriods("2026-03-15").map(({ from, to }) => [from, to])).toEqual([
      ["2026-03-01", "2026-03-15"],
      ["2026-02-01", "2026-02-28"],
      ["2025-12-16", "2026-03-15"],
    ]);
  });

  it("ignores an impossible period in the address bar", () => {
    const period = periodFrom(new URLSearchParams("from=2026-02-02&to=2026-01-01"));

    expect(period.from.endsWith("-01")).toBe(true);
  });
});
