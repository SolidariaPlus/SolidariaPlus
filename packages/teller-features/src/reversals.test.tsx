// @vitest-environment jsdom
import { TellerApiError, type ReversalStatus } from "@solidariaplus/teller-api";
import { cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { listAll } from "./board/reversals";
import { fakeApis, plain, renderAs } from "./test-render";
import { createFakeTellerApi, pageOf, receiptFor, transactionFor } from "./testing";

afterEach(cleanup);

const reversed = (folio: string, status: ReversalStatus, overrides = {}) =>
  transactionFor({
    receipt: receiptFor({ transactionId: folio, folio }),
    memberReference: "0193a1b2-0000-7000-8000-000000000001",
    reversal: {
      reversalId: `r-${folio}`,
      transactionId: folio,
      status,
      reason: "Valor equivocado",
      failedStep: undefined,
      requestedAt: new Date("2026-12-29T16:00:00Z"),
    },
    ...overrides,
  });

/** The chosen date answers {@code today}; the day before has nothing. */
function withOperations(...rows: ReturnType<typeof reversed>[]) {
  const apis = fakeApis();
  apis.tellerApi.listTransactions.mockImplementation(async ({ businessDate }) =>
    pageOf(businessDate === "2026-12-29" ? rows : []),
  );
  return apis;
}

async function board(apis: ReturnType<typeof fakeApis>) {
  const view = renderAs("BOARD", "/reversals", apis);
  fireEvent.change(await screen.findByLabelText("Fecha"), { target: { value: "2026-12-29" } });
  return view;
}

const authorize = async () => {
  fireEvent.click(await screen.findByRole("button", { name: "Revisar" }));
  const dialog = await screen.findByRole("dialog", { name: "¿Autorizar el reverso?" });
  fireEvent.click(within(dialog).getByRole("button", { name: "Autorizar reverso" }));
  return within(dialog);
};

describe("reversal list", () => {
  it("follows every page", async () => {
    const api = createFakeTellerApi();
    api.listTransactions
      .mockResolvedValueOnce(pageOf([reversed("a", "REQUESTED")], "c-1"))
      .mockResolvedValueOnce(pageOf([reversed("b", "REQUESTED")]));

    const rows = await listAll(api, { businessDate: "2026-12-29" });

    expect(rows.map((row) => row.receipt.folio)).toEqual(["a", "b"]);
    expect(api.listTransactions).toHaveBeenLastCalledWith({ businessDate: "2026-12-29" }, "c-1");
  });
});

describe("reversals of the board", () => {
  it("groups them by status with the member number", async () => {
    await board(
      withOperations(
        reversed("001-000001", "REQUESTED"),
        reversed("001-000002", "COMPLETED"),
        reversed("001-000003", "FAILED", {
          reversal: {
            reversalId: "r-3",
            transactionId: "001-000003",
            status: "FAILED",
            reason: "Duplicado",
            failedStep: "SAVINGS_MOVEMENT",
            requestedAt: new Date("2026-12-29T16:00:00Z"),
          },
        }),
      ),
    );

    expect(await screen.findByRole("cell", { name: "001-000001" })).toBeTruthy();
    expect(screen.getByRole("cell", { name: "000007" })).toBeTruthy();
    expect(screen.queryByRole("cell", { name: "001-000002" })).toBeNull();
    expect(screen.getByRole("tab", { name: "Completados (1)" })).toBeTruthy();

    fireEvent.click(screen.getByRole("tab", { name: "Fallidos (1)" }));

    expect(screen.getByRole("cell", { name: "001-000003" })).toBeTruthy();
    expect(screen.getByText("Falló al mover el ahorro")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Revisar" })).toBeNull();
  });

  it("includes what was asked about the day before", async () => {
    const apis = fakeApis();
    apis.tellerApi.listTransactions.mockImplementation(async ({ businessDate }) =>
      pageOf(businessDate === "2026-12-28" ? [reversed("001-000009", "REQUESTED")] : []),
    );

    await board(apis);

    expect(await screen.findByRole("cell", { name: "001-000009" })).toBeTruthy();
  });

  it("authorizes once after showing what will happen", async () => {
    const { tellerApi } = await board(withOperations(reversed("001-000001", "REQUESTED")));
    await screen.findByRole("cell", { name: "001-000001" });
    const reads = tellerApi.listTransactions.mock.calls.length;

    fireEvent.click(screen.getByRole("button", { name: "Revisar" }));
    const dialog = within(await screen.findByRole("dialog"));
    expect(dialog.getByText("Cuota ordinaria")).toBeTruthy();
    expect(dialog.getByText(/Valor equivocado/)).toBeTruthy();
    const confirm = dialog.getByRole("button", { name: "Autorizar reverso" });
    fireEvent.click(confirm);
    fireEvent.click(confirm);

    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    expect(tellerApi.authorizeReversal).toHaveBeenCalledTimes(1);
    expect(tellerApi.authorizeReversal).toHaveBeenCalledWith("r-001-000001");
    await waitFor(() =>
      expect(tellerApi.listTransactions.mock.calls.length).toBeGreaterThan(reads),
    );
  });

  it("says that another person has to authorize it", async () => {
    const apis = withOperations(reversed("001-000001", "REQUESTED"));
    apis.tellerApi.authorizeReversal.mockRejectedValue(
      new TellerApiError("SAME_PERSON_NOT_ALLOWED"),
    );
    await board(apis);

    const dialog = await authorize();

    expect(await dialog.findByText("Debe autorizarlo otra persona.")).toBeTruthy();
  });

  it("shows the till of each session of the day", async () => {
    const apis = withOperations(
      reversed("001-000001", "REQUESTED", { sessionId: "s-aaaa1111" }),
      reversed("001-000002", "REQUESTED", { sessionId: "s-bbbb2222" }),
    );
    apis.tellerApi.getSessionCashSummary.mockImplementation(async (sessionId) => ({
      sessionId,
      received: 41_000,
      paidOut: 8_000,
      reversed: 0,
      net: 33_000,
      transactions: 7,
      unresolved: sessionId === "s-bbbb2222" ? 2 : 0,
    }));
    await board(apis);

    const second = await screen.findByRole("region", { name: "Sesión …2222" });

    expect(screen.getByRole("region", { name: "Sesión …1111" })).toBeTruthy();
    await waitFor(() => expect(plain(second.textContent)).toContain("$410,00"));
    expect(second.textContent).toContain("2 operaciones sin resolver");
  });

  it("is only for the board", async () => {
    const { tellerApi } = renderAs("TELLER", "/reversals");

    expect(await screen.findByRole("heading", { name: /acceso/i })).toBeTruthy();
    expect(tellerApi.listTransactions).not.toHaveBeenCalled();
  });
});
