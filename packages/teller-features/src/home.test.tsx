// @vitest-environment jsdom
import { createSavingsModule } from "@solidariaplus/savings-features";
import { cleanup, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { createTellerModule, WithdrawBalanceButton } from "./index";
import { fakeApis, plain, renderAs } from "./test-render";
import { pageOf } from "./testing";

afterEach(cleanup);

function memberHome(apis = fakeApis()) {
  return renderAs("MEMBER", "/member", apis, [
    createSavingsModule(apis, { balanceAction: <WithdrawBalanceButton /> }),
    createTellerModule(apis),
  ]);
}

describe("member home", () => {
  it("offers the withdrawal next to the balance and shows the last receipt", async () => {
    memberHome();

    const withdraw = await screen.findByRole("link", { name: "Retirar en ventanilla" });
    expect(withdraw.getAttribute("href")).toBe("/withdraw");
    const last = await screen.findByRole("region", { name: "Último comprobante" });
    expect(plain(last.textContent)).toContain("001-000008");
    expect(plain(last.textContent)).toContain("$35,00");
  });

  it("shows no last receipt while the member has none", async () => {
    const apis = fakeApis();
    apis.tellerApi.listMyReceipts.mockResolvedValue(pageOf([]));
    memberHome(apis);

    await screen.findByRole("link", { name: "Retirar en ventanilla" });

    expect(screen.queryByRole("region", { name: "Último comprobante" })).toBeNull();
  });

  it("gives the teller a way into the window", async () => {
    renderAs("TELLER", "/teller");

    const open = await screen.findByRole("link", { name: "Abrir ventanilla" });
    expect(open.getAttribute("href")).toBe("/cash-window");
  });

  it("gives the board a way into the reversals", async () => {
    renderAs("BOARD", "/board");

    const open = await screen.findByRole("link", { name: "Ver reversos" });
    expect(open.getAttribute("href")).toBe("/reversals");
  });

  it("does not ask for member receipts on the staff home", async () => {
    const { tellerApi } = renderAs("TELLER", "/teller");

    expect(await screen.findByRole("heading", { level: 1 })).toBeTruthy();
    expect(tellerApi.listMyReceipts).not.toHaveBeenCalled();
  });
});
