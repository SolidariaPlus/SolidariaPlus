import { claimsFor } from "@solidariaplus/app-features/testing";
import { act, cleanup, configure, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { App } from "./App";
import { createFakeBridge } from "./test/fake-bridge";

// The first render is slow when the whole monorepo is being checked at once.
configure({ asyncUtilTimeout: 10_000 });

afterEach(() => {
  cleanup();
  window.location.hash = "";
  sessionStorage.clear();
});

const heading = (name: string) => screen.findByRole("heading", { name });

describe("desktop sign-in", () => {
  it("waits for the user before opening the sign-in window", async () => {
    const bridge = createFakeBridge();
    render(<App bridge={bridge} />);

    await heading("Inicia sesión en Solidaria+");
    expect(bridge.signIn).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole("button", { name: "Iniciar sesión" }));
    await heading("Panel de ventanilla");
  });

  it("stays on the sign-in screen when the window is closed", async () => {
    const bridge = createFakeBridge();
    bridge.signIn.mockResolvedValueOnce({
      ok: false,
      error: { code: "sign_in_cancelled", message: "closed" },
    });
    render(<App bridge={bridge} />);

    fireEvent.click(await screen.findByRole("button", { name: "Iniciar sesión" }));

    await heading("Inicia sesión en Solidaria+");
    fireEvent.click(await screen.findByRole("button", { name: "Iniciar sesión" }));
    await heading("Panel de ventanilla");
  });

  it("explains a failed sign-in with the code of the main process", async () => {
    const bridge = createFakeBridge();
    bridge.signIn.mockResolvedValueOnce({
      ok: false,
      error: { code: "AUTH_ACCOUNT_LOCKED", message: "locked" },
    });
    render(<App bridge={bridge} />);

    fireEvent.click(await screen.findByRole("button", { name: "Iniciar sesión" }));

    await heading("No pudimos completar el inicio de sesión");
    expect(screen.getByText(/15 minutos/)).toBeDefined();
    fireEvent.click(screen.getByRole("button", { name: "Intentar de nuevo" }));
    await heading("Panel de ventanilla");
  });

  it("offers to retry instead of asking for the password when offline", async () => {
    const bridge = createFakeBridge(claimsFor());
    bridge.restoreSession.mockResolvedValueOnce({
      ok: false,
      error: { code: "network_error", message: "offline" },
    });
    render(<App bridge={bridge} />);

    fireEvent.click(await screen.findByRole("button", { name: "Reintentar" }));
    await heading("Panel de ventanilla");
  });
});

describe("desktop navigation", () => {
  it("follows the same links as the web client", async () => {
    render(<App bridge={createFakeBridge(claimsFor())} />);

    fireEvent.click(await screen.findByRole("link", { name: "Emitir código" }));

    expect(await screen.findByLabelText("Número de socio")).toBeDefined();
    expect(window.location.hash).toBe("#/activation-codes/new");
  });

  it("blocks a screen outside the role of the user", async () => {
    window.location.hash = "#/members/new";
    render(<App bridge={createFakeBridge(claimsFor({ roles: ["MEMBER"] }))} />);

    await heading("No tienes acceso a esta sección");
  });

  it("signs out and lands on the signed-out page", async () => {
    const bridge = createFakeBridge(claimsFor());
    render(<App bridge={bridge} />);

    fireEvent.click(await screen.findByRole("button", { name: "Cerrar sesión" }));
    const dialog = await screen.findByRole("dialog", { name: "¿Cerrar sesión?" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Cerrar sesión" }));

    await heading("Cerraste sesión");
    expect(bridge.signOut).toHaveBeenCalledWith("current");
  });

  it("shows the expired page when the main process loses the session", async () => {
    const bridge = createFakeBridge(claimsFor());
    render(<App bridge={bridge} />);
    await heading("Panel de ventanilla");

    act(() => bridge.expire());

    await heading("Tu sesión terminó");
  });

  it("moves between sections with the keyboard and goes back", async () => {
    render(<App bridge={createFakeBridge(claimsFor())} />);
    await heading("Panel de ventanilla");
    const back = () => screen.getByRole("button", { name: "Atrás" }) as HTMLButtonElement;
    expect(back().disabled).toBe(true);

    // Inicio, Cuentas de ahorros, then the entries of the other modules.
    fireEvent.keyDown(window, { key: "2", ctrlKey: true });
    await screen.findByRole("heading", { level: 1, name: "Cuentas de ahorros" });
    expect(back().disabled).toBe(false);

    fireEvent.keyDown(window, { key: "ArrowLeft", altKey: true });
    await heading("Panel de ventanilla");
    expect(back().disabled).toBe(true);
  });

  it("ignores AltGr, which reports Ctrl and Alt", async () => {
    render(<App bridge={createFakeBridge(claimsFor())} />);
    await heading("Panel de ventanilla");

    fireEvent.keyDown(window, { key: "2", ctrlKey: true, altKey: true });

    expect(window.location.hash).toBe("#/teller");
  });
});
