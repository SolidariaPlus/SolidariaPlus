// @vitest-environment jsdom
import { cleanup, fireEvent, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { fakeApis, plain, renderAs } from "./test-render";
import { pageOf, receiptFor } from "./testing";

afterEach(cleanup);

const withdrawal = receiptFor({
  transactionId: "t-2",
  folio: "001-000004",
  total: 8_000,
  items: [{ purpose: "SAVINGS_WITHDRAWAL", amount: 8_000 }],
});

describe("my receipts", () => {
  it("lists the receipts of the member with the sign of the cash", async () => {
    const apis = fakeApis();
    apis.tellerApi.listMyReceipts.mockResolvedValue(pageOf([receiptFor(), withdrawal]));
    renderAs("MEMBER", "/my-receipts", apis);

    const table = await screen.findByRole("table", { name: "Mis comprobantes" });

    expect(plain(table.textContent)).toContain("001-000004");
    expect(plain(table.textContent)).toContain("−$80,00");
    expect(plain(table.textContent)).not.toContain("−$35,00");
  });

  it("shows the money of a reversed withdrawal as returned", async () => {
    const apis = fakeApis();
    const returned = receiptFor({ ...withdrawal, transactionId: "t-3", kind: "REVERSAL" });
    apis.tellerApi.listMyReceipts.mockResolvedValue(pageOf([returned]));
    renderAs("MEMBER", "/my-receipts", apis);

    const table = await screen.findByRole("table", { name: "Mis comprobantes" });

    expect(plain(table.textContent)).toContain("$80,00");
    expect(plain(table.textContent)).not.toContain("−");
  });

  it("opens the receipt from anywhere in its row", async () => {
    const apis = fakeApis();
    apis.tellerApi.listMyReceipts.mockResolvedValue(pageOf([receiptFor(), withdrawal]));
    renderAs("MEMBER", "/my-receipts", apis);
    const table = await screen.findByRole("table", { name: "Mis comprobantes" });

    fireEvent.click(within(table).getByRole("cell", { name: "001-000004" }));

    expect(await screen.findByRole("region", { name: "Comprobante 001-000004" })).toBeTruthy();
  });

  it("shows the chosen receipt and verifies it", async () => {
    const apis = fakeApis();
    apis.tellerApi.listMyReceipts.mockResolvedValue(pageOf([receiptFor(), withdrawal]));
    renderAs("MEMBER", "/my-receipts", apis);

    fireEvent.click(await screen.findByRole("button", { name: "Retiro" }));

    const detail = await screen.findByRole("region", { name: "Comprobante 001-000004" });
    expect(within(detail).getByText("Retiro de ahorro")).toBeTruthy();
    expect(await within(detail).findByText(/Verificado con la asociación/)).toBeTruthy();
    expect(apis.tellerApi.verifyReceipt).toHaveBeenCalledWith("001-000004", 8_000, "9f3a5c1e");
  });

  it("appends the next page", async () => {
    const apis = fakeApis();
    apis.tellerApi.listMyReceipts
      .mockResolvedValueOnce(pageOf([receiptFor()], "c-1"))
      .mockResolvedValueOnce(pageOf([withdrawal]));
    renderAs("MEMBER", "/my-receipts", apis);

    fireEvent.click(await screen.findByRole("button", { name: "Ver más" }));

    expect(await screen.findByRole("button", { name: "Retiro" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "Cobro de cuotas" })).toBeTruthy();
    expect(apis.tellerApi.listMyReceipts).toHaveBeenLastCalledWith("c-1");
    expect(screen.queryByRole("button", { name: "Ver más" })).toBeNull();
  });

  it("says when there is nothing yet", async () => {
    const apis = fakeApis();
    apis.tellerApi.listMyReceipts.mockResolvedValue(pageOf([]));
    renderAs("MEMBER", "/my-receipts", apis);

    expect(await screen.findByText("Aún no tienes comprobantes.")).toBeTruthy();
  });

  it("offers to retry after a failure", async () => {
    const apis = fakeApis();
    apis.tellerApi.listMyReceipts.mockRejectedValueOnce(new Error("down"));
    renderAs("MEMBER", "/my-receipts", apis);

    fireEvent.click(await screen.findByRole("button", { name: "Reintentar" }));

    expect(await screen.findByRole("table", { name: "Mis comprobantes" })).toBeTruthy();
  });

  it("is only for members", async () => {
    const { tellerApi } = renderAs("TELLER", "/my-receipts");

    expect(await screen.findByRole("heading", { name: /permiso|acceso/i })).toBeTruthy();
    expect(tellerApi.listMyReceipts).not.toHaveBeenCalled();
  });
});
