// @vitest-environment jsdom
import { TellerApiError } from "@solidariaplus/teller-api";
import { act, cleanup, fireEvent, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { fakeApis, plain, renderAs } from "./test-render";

beforeEach(() => vi.useFakeTimers({ shouldAdvanceTime: true }));
afterEach(() => {
  cleanup();
  vi.useRealTimers();
});

const generate = async () =>
  fireEvent.click(await screen.findByRole("button", { name: "Generar código de retiro" }));

const wait = (milliseconds: number) => act(() => vi.advanceTimersByTimeAsync(milliseconds));

function expiringIn(milliseconds: number) {
  const apis = fakeApis();
  apis.tellerApi.issueWithdrawalCode.mockImplementation(async () => ({
    code: "481027",
    expiresAt: new Date(Date.now() + milliseconds),
  }));
  return apis;
}

describe("withdrawal code", () => {
  it("is generated only when the member asks", async () => {
    const { tellerApi, container } = renderAs("MEMBER", "/withdraw");

    await screen.findByText("Disponible para retirar");
    expect(tellerApi.issueWithdrawalCode).not.toHaveBeenCalled();
    await generate();

    expect(await screen.findByText("481 027")).toBeTruthy();
    expect(plain(container.textContent)).toContain("Vence en 2:00");
    expect(JSON.stringify([{ ...localStorage }, { ...sessionStorage }])).not.toContain("481");
  });

  it("disappears when it expires", async () => {
    renderAs("MEMBER", "/withdraw");
    await generate();
    await screen.findByText("481 027");

    await wait(121_000);

    expect(screen.getByRole("heading", { name: "El código venció" })).toBeTruthy();
    expect(screen.queryByText("481 027")).toBeNull();
    expect(screen.getByRole("button", { name: "Generar otro código" })).toBeTruthy();
  });

  it("never counts more than the two minutes of a code", async () => {
    const { container } = renderAs("MEMBER", "/withdraw", expiringIn(3_600_000));
    await generate();
    await screen.findByText("481 027");

    expect(plain(container.textContent)).toContain("Vence en 2:00");
  });

  it("treats a code that is already past as expired", async () => {
    renderAs("MEMBER", "/withdraw", expiringIn(-1_000));
    await generate();

    expect(await screen.findByRole("heading", { name: "El código venció" })).toBeTruthy();
  });

  it("can be hidden", async () => {
    renderAs("MEMBER", "/withdraw");
    await generate();

    fireEvent.click(await screen.findByRole("button", { name: "Ocultar código" }));

    expect(screen.queryByText("481 027")).toBeNull();
    expect(screen.getByRole("button", { name: "Generar código de retiro" })).toBeTruthy();
  });

  it("says when the withdrawals with code are blocked", async () => {
    const apis = fakeApis();
    apis.tellerApi.issueWithdrawalCode.mockRejectedValue(new TellerApiError("RATE_LIMITED"));
    renderAs("MEMBER", "/withdraw", apis);
    await generate();

    expect(await screen.findByText("Retiros con código bloqueados")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "Generar código de retiro" })).toBeNull();
  });

  it("explains other failures and lets the member try again", async () => {
    const apis = fakeApis();
    apis.tellerApi.issueWithdrawalCode.mockRejectedValueOnce(new TellerApiError("network_error"));
    renderAs("MEMBER", "/withdraw", apis);
    await generate();

    expect(await screen.findByRole("alert")).toBeTruthy();
    await generate();

    expect(await screen.findByText("481 027")).toBeTruthy();
  });

  it("asks for one code on a double click", async () => {
    const { tellerApi } = renderAs("MEMBER", "/withdraw");
    const button = await screen.findByRole("button", { name: "Generar código de retiro" });

    fireEvent.click(button);
    fireEvent.click(button);
    await screen.findByText("481 027");

    expect(tellerApi.issueWithdrawalCode).toHaveBeenCalledTimes(1);
  });
});
