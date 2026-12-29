// @vitest-environment jsdom
import { TellerApiError } from "@solidariaplus/teller-api";
import { cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { fakeApis, renderAs } from "./test-render";
import { pageOf, receiptFor, sessionFor, transactionFor } from "./testing";

afterEach(cleanup);

const withFolio = (folio: string, overrides = {}) =>
  transactionFor({
    receipt: receiptFor({ transactionId: folio, folio, ...overrides }),
  });

const reversal = {
  reversalId: "r-1",
  transactionId: "001-000003",
  status: "REQUESTED",
  reason: "Wrong",
  failedStep: undefined,
  requestedAt: new Date("2026-12-29T16:00:00Z"),
} as const;

const rowOf = async (folio: string) => {
  const cell = await screen.findByRole("cell", { name: folio });
  return within(cell.closest("tr") as HTMLTableRowElement);
};

const askReversal = async () => {
  fireEvent.click(await screen.findByRole("button", { name: "Pedir reverso" }));
  return within(await screen.findByRole("dialog", { name: "Pedir reverso" }));
};

const writeReason = (dialog: Awaited<ReturnType<typeof askReversal>>, reason: string) =>
  fireEvent.change(dialog.getByRole("textbox", { name: "Motivo" }), { target: { value: reason } });

const send = (dialog: Awaited<ReturnType<typeof askReversal>>) =>
  fireEvent.click(dialog.getByRole("button", { name: "Enviar a la junta" }));

describe("operations of the teller", () => {
  it("lists those of the open session", async () => {
    const { tellerApi } = renderAs("TELLER", "/operations");

    await screen.findByRole("cell", { name: "001-000008" });

    expect(tellerApi.listTransactions).toHaveBeenCalledWith(
      { sessionId: sessionFor().sessionId },
      undefined,
    );
    expect(screen.getByRole("cell", { name: "****0001" })).toBeTruthy();
  });

  it("names the column of the actions", async () => {
    renderAs("TELLER", "/operations");

    await screen.findByRole("cell", { name: "001-000008" });

    expect(screen.getByRole("columnheader", { name: "Acciones" }).textContent).toBe("Acciones");
  });

  it("offers the reversal only where it can be asked for", async () => {
    const apis = fakeApis();
    apis.tellerApi.listTransactions.mockResolvedValue(
      pageOf([
        withFolio("001-000001"),
        withFolio("001-000002", { status: "REVERSED" }),
        { ...withFolio("001-000003"), reversal },
        withFolio("001-000004", { kind: "REVERSAL" }),
      ]),
    );
    renderAs("TELLER", "/operations", apis);

    expect((await rowOf("001-000001")).getByRole("button", { name: "Pedir reverso" })).toBeTruthy();
    expect(screen.getAllByRole("button", { name: "Pedir reverso" })).toHaveLength(1);
    expect((await rowOf("001-000003")).getByText("Reverso solicitado")).toBeTruthy();
  });

  it("asks for a reversal with a reason", async () => {
    const apis = fakeApis();
    apis.tellerApi.listTransactions
      .mockResolvedValueOnce(pageOf([withFolio("001-000001")]))
      .mockResolvedValue(pageOf([{ ...withFolio("001-000001"), reversal }]));
    const { tellerApi } = renderAs("TELLER", "/operations", apis);
    const dialog = await askReversal();

    writeReason(dialog, "   ");
    send(dialog);
    expect(tellerApi.requestReversal).not.toHaveBeenCalled();
    writeReason(dialog, " Valor equivocado ");
    send(dialog);

    expect(await screen.findByText("Reverso solicitado")).toBeTruthy();
    expect(tellerApi.requestReversal).toHaveBeenCalledWith("001-000001", "Valor equivocado");
    await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
  });

  it("says in the dialog why the reversal was not accepted", async () => {
    const apis = fakeApis();
    apis.tellerApi.requestReversal.mockRejectedValue(
      new TellerApiError("TELLER_REVERSAL_WINDOW_EXPIRED"),
    );
    renderAs("TELLER", "/operations", apis);
    const dialog = await askReversal();

    writeReason(dialog, "Tarde");
    send(dialog);

    expect(await dialog.findByText("Ya pasó el plazo para reversar esta operación.")).toBeTruthy();
  });
});

describe("operations of the board", () => {
  it("lists those of a business date and offers no reversal request", async () => {
    const { tellerApi } = renderAs("BOARD", "/operations");

    await screen.findByRole("cell", { name: "001-000008" });
    fireEvent.change(screen.getByLabelText("Fecha"), { target: { value: "2026-12-01" } });

    await waitFor(() =>
      expect(tellerApi.listTransactions).toHaveBeenLastCalledWith(
        { businessDate: "2026-12-01" },
        undefined,
      ),
    );
    expect(screen.queryByRole("button", { name: "Pedir reverso" })).toBeNull();
    expect(tellerApi.getMyOpenSession).not.toHaveBeenCalled();
  });
});

describe("receipt lookup", () => {
  const search = async (folio: string) => {
    fireEvent.change(await screen.findByRole("textbox", { name: "Folio" }), {
      target: { value: folio },
    });
    fireEvent.click(screen.getByRole("button", { name: "Buscar" }));
  };

  it("shows and verifies the receipt of a folio", async () => {
    const { tellerApi } = renderAs("TELLER", "/receipts");

    await search("001-000008");

    expect(await screen.findByText(/Verificado con la asociación/)).toBeTruthy();
    expect(tellerApi.getReceipt).toHaveBeenCalledWith("001-000008");
  });

  it("says when the folio does not exist", async () => {
    const apis = fakeApis();
    apis.tellerApi.getReceipt.mockRejectedValue(new TellerApiError("NOT_FOUND"));
    renderAs("TELLER", "/receipts", apis);

    await search("001-999999");

    expect(await screen.findByText("No encontramos ese comprobante.")).toBeTruthy();
  });

  it("does not ask for a folio that cannot exist", async () => {
    const { tellerApi } = renderAs("TELLER", "/receipts");

    await search("8");

    expect(await screen.findByText("Escribe el folio como 001-000008.")).toBeTruthy();
    expect(tellerApi.getReceipt).not.toHaveBeenCalled();
  });
});
