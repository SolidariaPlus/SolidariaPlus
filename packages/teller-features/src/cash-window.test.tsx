// @vitest-environment jsdom
import { AuthError } from "@solidariaplus/auth";
import { TellerApiError } from "@solidariaplus/teller-api";
import { cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { fakeApis, plain, renderAs } from "./test-render";
import { receiptFor, sessionFor, transactionFor } from "./testing";

afterEach(() => {
  cleanup();
  localStorage.clear();
  sessionStorage.clear();
});

const type = (label: string | RegExp, value: string) =>
  fireEvent.change(screen.getByRole("textbox", { name: label }), { target: { value } });

const click = (name: string | RegExp) => fireEvent.click(screen.getByRole("button", { name }));

async function atTheWindow(apis = fakeApis()) {
  const view = renderAs("TELLER", "/cash-window", apis);
  await screen.findByRole("textbox", { name: "Número de socio" });
  return view;
}

async function findMember() {
  type("Número de socio", "7");
  click("Buscar");
  await screen.findByText("Socio 000007");
}

async function reviewCollection(cash = "35,00") {
  await screen.findByRole("checkbox", { name: /Cuota ordinaria/ });
  type("Efectivo recibido", cash);
  click("Revisar y cobrar");
  return screen.findByRole("dialog", { name: /¿Cobrar/ });
}

const reviewButton = () =>
  screen.getByRole<HTMLButtonElement>("button", { name: "Revisar y cobrar" });

describe("cash window", () => {
  it("shows the till of the open session", async () => {
    const { container } = await atTheWindow();

    const text = plain(container.textContent);
    expect(text).toContain("Caja ST-01");
    expect(text).toContain("Efectivo disponible$2330,00".replace("2330", "2.330"));
  });

  it("asks to open the till before any operation", async () => {
    const apis = fakeApis();
    apis.tellerApi.getMyOpenSession.mockResolvedValue(undefined);
    renderAs("TELLER", "/cash-window", apis);

    expect(await screen.findByText("No tienes una caja abierta.")).toBeTruthy();
    expect(screen.queryByRole("textbox", { name: "Número de socio" })).toBeNull();
  });

  it("is only for tellers", async () => {
    const { tellerApi } = renderAs("BOARD", "/cash-window");

    expect(await screen.findByRole("heading", { name: /acceso/i })).toBeTruthy();
    expect(tellerApi.getMyOpenSession).not.toHaveBeenCalled();
  });

  it("collects the dues of a member once", async () => {
    const { tellerApi } = await atTheWindow();
    await findMember();

    const dialog = await reviewCollection();
    const confirm = within(dialog).getByRole("button", { name: /^Cobrar/ });
    fireEvent.click(confirm);
    fireEvent.click(confirm);

    expect(await screen.findByRole("region", { name: "Comprobante 001-000008" })).toBeTruthy();
    expect(tellerApi.recordCollection).toHaveBeenCalledTimes(1);
    expect(tellerApi.recordCollection).toHaveBeenCalledWith({
      idempotencyKey: expect.stringMatching(/^[0-9a-f-]{36}$/) as string,
      memberId: "0193a1b2-0000-7000-8000-000000000001",
      cashReceived: 3_500,
      items: [
        { purpose: "ORDINARY_CONTRIBUTION", amount: 2_000 },
        { purpose: "EXTRAORDINARY_CONTRIBUTION", amount: 1_500 },
      ],
    });
    await waitFor(() => expect(tellerApi.getMyOpenSession).toHaveBeenCalledTimes(2));
  });

  it("waits until the cash equals the total", async () => {
    await atTheWindow();
    await findMember();
    await screen.findByRole("checkbox", { name: /Cuota ordinaria/ });

    for (const cash of ["", "34", "36", "1.000,00", "-35"]) {
      type("Efectivo recibido", cash);
      expect(reviewButton().disabled).toBe(true);
    }
    type("Efectivo recibido", "35");
    expect(reviewButton().disabled).toBe(false);
  });

  it("starts over for the next member", async () => {
    await atTheWindow();
    await findMember();
    const dialog = await reviewCollection();
    fireEvent.click(within(dialog).getByRole("button", { name: /^Cobrar/ }));

    fireEvent.click(await screen.findByRole("button", { name: "Siguiente socio" }));

    const number = screen.getByRole<HTMLInputElement>("textbox", { name: "Número de socio" });
    expect(number.value).toBe("");
    expect(document.activeElement).toBe(number);
  });

  it("records a deposit", async () => {
    const { tellerApi } = await atTheWindow();
    await findMember();
    fireEvent.click(screen.getByRole("tab", { name: "Depósito" }));

    type("Valor a depositar", "12,50");
    type("Efectivo recibido", "12,50");
    click("Revisar y cobrar");
    const dialog = await screen.findByRole("dialog", { name: /¿Cobrar/ });
    fireEvent.click(within(dialog).getByRole("button", { name: /^Cobrar/ }));

    await waitFor(() => expect(tellerApi.recordDeposit).toHaveBeenCalledTimes(1));
    expect(tellerApi.recordDeposit.mock.calls[0]?.[0]).toMatchObject({
      cashReceived: 1_250,
      items: [{ purpose: "SAVINGS_DEPOSIT", amount: 1_250 }],
    });
  });

  it("lets the amounts be typed when the dues cannot be read", async () => {
    const apis = fakeApis();
    apis.tellerApi.getOutstandingDues.mockRejectedValue(
      new TellerApiError("DEPENDENCY_UNAVAILABLE"),
    );
    await atTheWindow(apis);
    await findMember();

    expect(
      await screen.findByText("No pudimos consultar las cuotas. Escribe los montos."),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole("checkbox", { name: /Cuota ordinaria/ }));
    type("A cobrar: Cuota ordinaria", "4");
    type("Efectivo recibido", "4");
    expect(reviewButton().disabled).toBe(false);
  });

  it("says that a member is not enabled and still collects dues", async () => {
    await atTheWindow();
    await findMember();

    expect(screen.getByText("No habilitado")).toBeTruthy();
    expect(await screen.findByRole("checkbox", { name: /Cuota ordinaria/ })).toBeTruthy();
  });

  it("says when there is no member with the number", async () => {
    const apis = fakeApis();
    apis.memberApi.listMembers.mockResolvedValue({
      members: [],
      totalCount: 0,
      hasNextPage: false,
      endCursor: undefined,
    });
    await atTheWindow(apis);

    type("Número de socio", "99");
    click("Buscar");

    expect(await screen.findByText("No hay un socio con ese número.")).toBeTruthy();
  });

  it("keeps the form after a rejection", async () => {
    const apis = fakeApis();
    apis.tellerApi.recordCollection.mockRejectedValue(new TellerApiError("MEMBER_NOT_ELIGIBLE"));
    await atTheWindow(apis);
    await findMember();

    const dialog = await reviewCollection();
    fireEvent.click(within(dialog).getByRole("button", { name: /^Cobrar/ }));

    expect(
      await screen.findByText("El socio no está habilitado para esta operación."),
    ).toBeTruthy();
    expect(screen.getByRole<HTMLInputElement>("textbox", { name: "Efectivo recibido" }).value).toBe(
      "35,00",
    );
  });
});

async function openWithdrawal(apis = fakeApis()) {
  const view = await atTheWindow(apis);
  await findMember();
  fireEvent.click(screen.getByRole("tab", { name: "Retiro" }));
  return view;
}

const deliverButton = () =>
  screen.getByRole<HTMLButtonElement>("button", { name: "Revisar y entregar" });

async function deliver(amount = "80", code = "481027") {
  type("Valor a entregar", amount);
  type("Código de retiro de la app del socio", code);
  click("Revisar y entregar");
  const dialog = await screen.findByRole("dialog", { name: /¿Entregar/ });
  fireEvent.click(within(dialog).getByRole("button", { name: /^Entregar/ }));
}

const NOTICE = "No entregues ni recibas efectivo todavía";
const KEY = "teller.pending:u-1";

describe("withdrawal at the window", () => {
  it("sends the code of the member and nothing else", async () => {
    const { tellerApi } = await openWithdrawal();

    await deliver();

    await screen.findByRole("region", { name: /Comprobante/ });
    expect(tellerApi.recordWithdrawal.mock.calls[0]?.[0]).toEqual({
      idempotencyKey: expect.any(String) as string,
      memberId: "0193a1b2-0000-7000-8000-000000000001",
      amount: 8_000,
      withdrawalCode: "481027",
    });
    expect(localStorage.getItem(KEY)).toBeNull();
  });

  it("sends a statement of the teller when the member has no app", async () => {
    const { tellerApi } = await openWithdrawal();

    type("Valor a entregar", "5");
    click("El socio no tiene la app: registrar una declaración");
    expect(deliverButton().disabled).toBe(true);
    type("Declaración del cajero", "  Se verificó su cédula ");
    click("Revisar y entregar");
    const dialog = await screen.findByRole("dialog", { name: /¿Entregar/ });
    fireEvent.click(within(dialog).getByRole("button", { name: /^Entregar/ }));

    await waitFor(() => expect(tellerApi.recordWithdrawal).toHaveBeenCalled());
    const sent = tellerApi.recordWithdrawal.mock.calls[0]?.[0];
    expect(sent?.attestation).toBe("Se verificó su cédula");
    expect(sent).not.toHaveProperty("withdrawalCode");
  });

  it.each([
    ["2000,01", "Supera el máximo por operación."],
    ["1999", "No hay efectivo suficiente en la caja."],
  ])("does not let %s be delivered", async (amount, reason) => {
    const apis = fakeApis();
    apis.tellerApi.getMyOpenSession.mockResolvedValue(sessionFor({ cashOnHand: 100_000 }));
    await openWithdrawal(apis);

    type("Valor a entregar", amount);
    type("Código de retiro de la app del socio", "481027");

    expect(screen.getByText(reason)).toBeTruthy();
    expect(deliverButton().disabled).toBe(true);
  });

  it("clears only the code when it is not valid", async () => {
    const apis = fakeApis();
    apis.tellerApi.recordWithdrawal.mockRejectedValue(
      new TellerApiError("TELLER_WITHDRAWAL_CODE_INVALID"),
    );
    await openWithdrawal(apis);

    await deliver();

    expect(await screen.findByText("El código de retiro no es válido o ya venció.")).toBeTruthy();
    const field = (name: string) => screen.getByRole<HTMLInputElement>("textbox", { name }).value;
    expect(field("Código de retiro de la app del socio")).toBe("");
    expect(field("Valor a entregar")).toBe("80");
    expect(localStorage.getItem(KEY)).toBeNull();
  });
});

describe("unknown outcome", () => {
  it.each([
    "TELLER_OPERATION_UNRESOLVED",
    "DEPENDENCY_UNAVAILABLE",
    "CONCURRENT_MODIFICATION",
    "network_error",
    "server_error",
    "invalid_response",
  ])("after %s asks again with the same key", async (code) => {
    const apis = fakeApis();
    apis.tellerApi.recordWithdrawal.mockRejectedValueOnce(new TellerApiError(code));
    const { tellerApi } = await openWithdrawal(apis);

    await deliver();
    expect(await screen.findByText(NOTICE)).toBeTruthy();
    expect(screen.queryByRole("textbox", { name: "Número de socio" })).toBeNull();
    click("Consultar de nuevo");

    await screen.findByRole("region", { name: /Comprobante/ });
    const [first, second] = tellerApi.recordWithdrawal.mock.calls;
    expect(second?.[0]).toEqual(first?.[0]);
    expect(localStorage.getItem(KEY)).toBeNull();
  });

  it("is remembered before the answer arrives, without the code", async () => {
    const apis = fakeApis();
    apis.tellerApi.recordWithdrawal.mockReturnValue(new Promise(() => {}));
    await openWithdrawal(apis);
    await deliver();

    const stored = localStorage.getItem(KEY) ?? "";
    expect(stored).toContain('"amount":8000');
    expect(stored).not.toContain("withdrawalCode");
    expect(stored).not.toContain("481027");
    cleanup();
    renderAs("TELLER", "/cash-window");

    expect(await screen.findByText(NOTICE)).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Consultar de nuevo" })).toBeNull();
    click("Ya lo verifiqué");
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Sí, ya lo verifiqué" }));

    expect(await screen.findByRole("textbox", { name: "Número de socio" })).toBeTruthy();
    expect(localStorage.getItem(KEY)).toBeNull();
  });

  it("can be asked again after a reload when it needs no code", async () => {
    const apis = fakeApis();
    apis.tellerApi.recordCollection.mockRejectedValueOnce(new TellerApiError("network_error"));
    await atTheWindow(apis);
    await findMember();
    const dialog = await reviewCollection();
    fireEvent.click(within(dialog).getByRole("button", { name: /^Cobrar/ }));
    await screen.findByText(NOTICE);
    cleanup();

    const { tellerApi } = renderAs("TELLER", "/cash-window");
    fireEvent.click(await screen.findByRole("button", { name: "Consultar de nuevo" }));

    await screen.findByRole("region", { name: /Comprobante/ });
    expect(tellerApi.recordCollection.mock.calls[0]?.[0]).toEqual(
      apis.tellerApi.recordCollection.mock.calls[0]?.[0],
    );
  });

  it.each([
    ["MEMBER_NOT_ELIGIBLE", false],
    ["FORBIDDEN", true],
  ])("answered %s on the second try keeps it: %s", async (code, kept) => {
    const apis = fakeApis();
    apis.tellerApi.recordWithdrawal
      .mockRejectedValueOnce(new TellerApiError("network_error"))
      .mockRejectedValueOnce(new TellerApiError(code));
    await openWithdrawal(apis);
    await deliver();

    fireEvent.click(await screen.findByRole("button", { name: "Consultar de nuevo" }));

    expect(await screen.findByRole("alert")).toBeTruthy();
    expect(localStorage.getItem(KEY) !== null).toBe(kept);
    expect(screen.queryByText(NOTICE) !== null).toBe(kept);
  });

  it("survives the end of the session", async () => {
    const apis = fakeApis();
    apis.tellerApi.recordWithdrawal.mockRejectedValue(new AuthError("session_expired"));
    await openWithdrawal(apis);

    await deliver();

    expect(await screen.findByText(NOTICE)).toBeTruthy();
    expect(localStorage.getItem(KEY)).not.toBeNull();
  });

  it("is still there after the application is closed", async () => {
    const apis = fakeApis();
    apis.tellerApi.recordCollection.mockRejectedValueOnce(new TellerApiError("network_error"));
    await atTheWindow(apis);
    await findMember();
    const dialog = await reviewCollection();
    fireEvent.click(within(dialog).getByRole("button", { name: /^Cobrar/ }));
    await screen.findByText(NOTICE);
    cleanup();
    // Closing the window drops the session storage and keeps the local one.
    sessionStorage.clear();

    renderAs("TELLER", "/cash-window");

    expect(await screen.findByText(NOTICE)).toBeTruthy();
  });

  it("is not replaced by an operation of a second window", async () => {
    const { tellerApi } = await atTheWindow();
    await findMember();
    const dialog = await reviewCollection();
    // Another tab of the same teller leaves an operation of its own unanswered.
    const other = JSON.stringify({
      memberNumber: "000009",
      operation: {
        kind: "deposit",
        input: {
          idempotencyKey: "other",
          memberId: "m",
          cashReceived: 100,
          items: [{ purpose: "SAVINGS_DEPOSIT", amount: 100 }],
        },
      },
    });
    localStorage.setItem(KEY, other);

    fireEvent.click(within(dialog).getByRole("button", { name: /^Cobrar/ }));

    expect(await screen.findByText(NOTICE)).toBeTruthy();
    expect(screen.getByText("Depósito · socio 000009")).toBeTruthy();
    expect(tellerApi.recordCollection).not.toHaveBeenCalled();
    expect(localStorage.getItem(KEY)).toBe(other);
  });

  it("belongs to the teller who sent it", async () => {
    localStorage.setItem(
      "teller.pending:u-2",
      JSON.stringify({
        memberNumber: "000009",
        operation: { kind: "deposit", input: { idempotencyKey: "k", memberId: "m" } },
      }),
    );

    await atTheWindow();

    expect(screen.queryByText(NOTICE)).toBeNull();
  });
});

describe("unresolved operations of the teller", () => {
  const unanswered = transactionFor({
    receipt: receiptFor({ folio: undefined, status: "UNRESOLVED", verificationCode: undefined }),
  });

  function withUnanswered() {
    const apis = fakeApis();
    apis.tellerApi.listMyUnresolvedOperations.mockResolvedValue([unanswered]);
    return apis;
  }

  const panel = () => screen.findByRole("region", { name: "Operaciones sin resolver" });

  it("are listed with their member and total", async () => {
    await atTheWindow(withUnanswered());

    const text = plain((await panel()).textContent);
    expect(text).toContain("Cobro de cuotas · socio ****0001");
    expect(text).toContain("$35,00");
  });

  it("are not shown when there is none", async () => {
    const { tellerApi } = await atTheWindow();

    await waitFor(() => expect(tellerApi.listMyUnresolvedOperations).toHaveBeenCalled());
    expect(screen.queryByRole("region", { name: "Operaciones sin resolver" })).toBeNull();
  });

  it("give their receipt when they are sent again", async () => {
    const { tellerApi } = await atTheWindow(withUnanswered());
    await panel();

    click("Consultar de nuevo");

    expect(await screen.findByRole("region", { name: "Comprobante 001-000008" })).toBeTruthy();
    expect(tellerApi.resendOperation).toHaveBeenCalledWith(unanswered.receipt.transactionId);
  });

  it("say why and are read again when the resend fails", async () => {
    const apis = withUnanswered();
    apis.tellerApi.resendOperation.mockRejectedValue(
      new TellerApiError("TELLER_OPERATION_UNRESOLVED"),
    );
    await atTheWindow(apis);
    await panel();

    click("Consultar de nuevo");

    expect(await screen.findByRole("alert")).toBeTruthy();
    await waitFor(() => expect(apis.tellerApi.listMyUnresolvedOperations).toHaveBeenCalledTimes(2));
  });

  it("can be sent again after the till was closed", async () => {
    const apis = withUnanswered();
    apis.tellerApi.getMyOpenSession.mockResolvedValue(undefined);
    renderAs("TELLER", "/cash-window", apis);

    expect(await panel()).toBeTruthy();
  });
});
