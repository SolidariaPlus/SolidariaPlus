// @vitest-environment jsdom
import { ThemeProvider } from "@mui/material";
import {
  AuthProvider,
  ModuleProviders,
  protectedRoutes,
  type AppModule,
} from "@solidariaplus/app-features";
import { claimsFor, createFakeAuthClient } from "@solidariaplus/app-features/testing";
import { ContributionsApiError } from "@solidariaplus/contributions-api";
import { createMembersModule } from "@solidariaplus/members-features";
import { createFakeMemberApi } from "@solidariaplus/members-features/testing";
import { solidariaTheme } from "@solidariaplus/ui/theme";
import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter, Routes } from "react-router";
import { afterEach, describe, expect, it } from "vitest";
import { createContributionsModule, MemberDuesPanel } from "./module";
import { createFakeContributionsApi, duesFor } from "./testing";

afterEach(cleanup);

const MEMBER_ID = "0193a1b2-0000-7000-8000-000000000001";

function open(role: string, path: string, contributionsApi = createFakeContributionsApi()) {
  const memberApi = createFakeMemberApi();
  const modules: AppModule[] = [
    createContributionsModule({ contributionsApi, memberApi }),
    createMembersModule(memberApi, { MemberPanel: MemberDuesPanel }),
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
  return { contributionsApi, memberApi };
}

const type = (label: string, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
const press = (name: string) => fireEvent.click(screen.getByRole("button", { name }));
const forbidden = () => screen.findByText("No tienes acceso a esta sección");

describe("dues", () => {
  it("shows a member their dues, total and arrears", async () => {
    const { contributionsApi } = open("MEMBER", "/dues");

    const table = await screen.findByRole("table", { name: "Cuotas pendientes" });

    expect(within(table).getByText("Cuota extraordinaria, acta ASM-2026/001")).toBeTruthy();
    expect(table.textContent).toContain("12,50");
    expect(screen.getByText(/2 cuotas vencidas/)).toBeTruthy();
    expect(contributionsApi.getMemberDues).not.toHaveBeenCalled();
  });

  it("tells a member who owes nothing", async () => {
    const api = createFakeContributionsApi();
    api.getMyDues.mockResolvedValue(
      duesFor({
        dues: [],
        totalOutstanding: 0,
        arrears: { inArrears: false, overdueDuesCount: 0, overdueAmount: 0, since: undefined },
      }),
    );

    open("MEMBER", "/dues", api);

    expect(await screen.findByText("Sin cuotas pendientes")).toBeTruthy();
    expect(screen.queryByText("En mora")).toBeNull();
  });

  it("lets a teller find the dues of a member from their number", async () => {
    const { contributionsApi } = open("TELLER", "/dues/lookup");

    await screen.findByLabelText("Número de socio");
    type("Número de socio", "7");
    press("Ver cuotas");

    expect(await screen.findByRole("table", { name: "Cuotas pendientes" })).toBeTruthy();
    expect(contributionsApi.getMemberDues).toHaveBeenCalled();
    expect(screen.queryByText("Emitir cuota extraordinaria")).toBeNull();
  });

  it("explains a member that MS-04 does not know yet", async () => {
    const api = createFakeContributionsApi();
    api.getMemberDues.mockRejectedValue(new ContributionsApiError("MEMBER_NOT_FOUND"));

    open("BOARD", `/members/${MEMBER_ID}/dues`, api);

    expect(await screen.findByText(/todavía no tiene registrado a este socio/)).toBeTruthy();
  });
});

describe("interest rates", () => {
  it("shows the history with the rate in force", async () => {
    open("ACCOUNTANT", "/interest-rates");

    const table = await screen.findByRole("table", { name: "Historial de tasas" });
    const [, first] = within(table).getAllByRole("row");

    expect(first?.textContent).toContain("Vigente");
    expect(first?.textContent).toContain("3,65 %");
    expect(screen.queryByRole("button", { name: "Revisar tasa" })).toBeNull();
  });

  it("asks the board to confirm before setting a rate", async () => {
    const { contributionsApi } = open("BOARD", "/interest-rates");
    await screen.findByRole("table", { name: "Historial de tasas" });

    type("Tasa anual (%)", "4,25");
    type("Rige desde", "2027-01-01");
    press("Revisar tasa");
    expect(contributionsApi.setInterestRate).not.toHaveBeenCalled();
    press("Fijar tasa");

    expect(await screen.findByText(/La tasa de 4,25 % rige desde el 01\/01\/2027/)).toBeTruthy();
    expect(contributionsApi.setInterestRate).toHaveBeenCalledWith({
      productCode: "SAVINGS",
      annualRate: "0.0425",
      effectiveFrom: "2027-01-01",
    });
    await waitFor(() => expect(contributionsApi.listInterestRates).toHaveBeenCalledTimes(2));
  });
});

describe("extraordinary due", () => {
  it("rejects an incomplete form without calling the service", async () => {
    const { contributionsApi } = open("BOARD", "/dues/extraordinary");
    await screen.findByLabelText("Número de acta");

    press("Revisar emisión");

    expect(screen.getByText(/monto mayor que cero/)).toBeTruthy();
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(contributionsApi.issueExtraordinaryDue).not.toHaveBeenCalled();
  });

  it("issues it in cents after confirmation", async () => {
    const { contributionsApi } = open("BOARD", "/dues/extraordinary");
    await screen.findByLabelText("Número de acta");

    type("Monto por socio (USD)", "10,50");
    type("Fecha de vencimiento", "2027-02-15");
    type("Número de acta", "asm-2026/014");
    type("Fecha del acta", "2026-01-10");
    press("Revisar emisión");
    press("Emitir cuota");

    expect(await screen.findByText(/Socios que la recibieron: 4/)).toBeTruthy();
    expect(contributionsApi.issueExtraordinaryDue).toHaveBeenCalledWith({
      amount: 1050,
      dueDate: "2027-02-15",
      minutesNumber: "ASM-2026/014",
      minutesDate: "2026-01-10",
    });
  });

  it("is closed to a teller", async () => {
    open("TELLER", "/dues/extraordinary");

    expect(await forbidden()).toBeTruthy();
  });
});

describe("interest reconciliation", () => {
  it("compares the chosen month", async () => {
    const { contributionsApi } = open("ACCOUNTANT", "/interest-reconciliation?month=2025-11");

    expect(await screen.findByText("Cuadra")).toBeTruthy();
    expect(contributionsApi.getInterestReconciliation).toHaveBeenCalledWith("2025-11");
  });

  it.each(["BOARD", "TELLER", "MEMBER"])("is closed to the role %s", async (role) => {
    const { contributionsApi } = open(role, "/interest-reconciliation");

    expect(await forbidden()).toBeTruthy();
    expect(contributionsApi.getInterestReconciliation).not.toHaveBeenCalled();
  });
});
