import { ERROR_MESSAGES_ES, AuthError } from "@solidariaplus/auth";
import { act, cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { ROLE_DASHBOARDS, dashboardPathForRoles } from "@solidariaplus/app-features";
import {
  claimsFor,
  createFakeAuthClient,
  createFakeIdentityApi,
} from "@solidariaplus/app-features/testing";
import { renderApp } from "../test/render-app";

afterEach(() => {
  cleanup();
  sessionStorage.clear();
});

describe("sign-in flow", () => {
  it("sends anonymous visitors straight to the authorization server", async () => {
    const client = createFakeAuthClient();
    renderApp(client, { path: "/" });

    await waitFor(() => expect(client.signIn).toHaveBeenCalledOnce());
    expect(screen.getByRole("status").textContent).toContain("inicio de sesión seguro");
  });

  it("returns an authenticated visitor from /signin to their role dashboard", async () => {
    const client = createFakeAuthClient(claimsFor({ roles: ["MEMBER"] }));
    renderApp(client, { path: "/signin" });

    expect(await screen.findByRole("heading", { name: "Inicio del socio" })).toBeDefined();
    expect(client.signIn).not.toHaveBeenCalled();
  });

  it("starts OAuth without waiting for a stalled session restore", async () => {
    const client = createFakeAuthClient();
    client.restoreSession.mockImplementation(() => new Promise(() => {}));
    renderApp(client, { path: "/signin" });

    await waitFor(() => expect(client.signIn).toHaveBeenCalledOnce());
    expect(screen.getByRole("status").textContent).toContain("inicio de sesión seguro");
  });

  it("completes the callback and opens the home page (B6)", async () => {
    const client = createFakeAuthClient();
    renderApp(client, { path: "/callback" });

    expect(
      await screen.findByRole("heading", { level: 1, name: "Panel de ventanilla" }),
    ).toBeDefined();
    expect(client.completeSignIn).toHaveBeenCalledOnce();
  });

  it.each(ROLE_DASHBOARDS)(
    "routes the authenticated $role role to $path after the callback",
    async ({ role, path, title }) => {
      const client = createFakeAuthClient(undefined, claimsFor({ roles: [role] }));
      renderApp(client, { path: "/callback" });

      expect(await screen.findByRole("heading", { name: title })).toBeDefined();
      expect(dashboardPathForRoles([role])).toBe(path);
      expect(client.completeSignIn).toHaveBeenCalledOnce();
    },
  );

  it("shows A7 with the Spanish message when the callback fails", async () => {
    const client = createFakeAuthClient();
    client.completeSignIn.mockRejectedValueOnce(new AuthError("access_denied"));
    renderApp(client, { path: "/callback" });

    expect(
      await screen.findByRole("heading", { name: "No pudimos completar el inicio de sesión" }),
    ).toBeDefined();
    expect(screen.getByText(ERROR_MESSAGES_ES.access_denied)).toBeDefined();
    expect(screen.getByRole("complementary", { name: "Qué puedes hacer" })).toBeDefined();

    fireEvent.click(screen.getByRole("button", { name: "Intentar de nuevo" }));
    await waitFor(() => expect(client.signIn).toHaveBeenCalledOnce());
  });
});

describe("home (B6)", () => {
  it("shows the teller card, the role chip and the session window", async () => {
    renderApp(createFakeAuthClient(claimsFor()), { path: "/" });

    expect(await screen.findByRole("heading", { name: "Panel de ventanilla" })).toBeDefined();
    expect(screen.getByText("Cajero")).toBeDefined();
    expect(
      screen.getByText(/Sesión iniciada hoy a las 08:02\. Se cerrará a las 18:02/),
    ).toBeDefined();
    expect(screen.getByRole("link", { name: "Emitir código" }).getAttribute("href")).toBe(
      "/activation-codes/new",
    );
    expect(screen.queryByRole("link", { name: "Restablecer" })).toBeNull();
    expect(screen.getByText("Tus módulos aparecerán aquí")).toBeDefined();
    expect(screen.queryByText("Datos de demostración")).toBeNull();
  });

  it("shows the reset card only to the President or the Compliance delegate", async () => {
    renderApp(createFakeAuthClient(claimsFor({ roles: ["BOARD"], functions: ["PRESIDENT"] })), {
      path: "/",
    });

    expect(await screen.findByRole("link", { name: "Restablecer" })).toBeDefined();
    expect(await screen.findByRole("heading", { name: "Panel de junta directiva" })).toBeDefined();
    expect(screen.queryByRole("link", { name: "Emitir código" })).toBeNull();
    expect(screen.getByText("Presidencia")).toBeDefined();
  });

  it.each(ROLE_DASHBOARDS)("routes the $role role to $path", async ({ role, path, title }) => {
    expect(dashboardPathForRoles([role])).toBe(path);
    renderApp(createFakeAuthClient(claimsFor({ roles: [role] })), { path: "/" });

    expect(await screen.findByRole("heading", { name: title })).toBeDefined();
  });

  it("keeps a shared dashboard for users with multiple roles", async () => {
    renderApp(
      createFakeAuthClient(claimsFor({ roles: ["BOARD", "TELLER"], functions: ["PRESIDENT"] })),
      { path: "/" },
    );

    expect(await screen.findByRole("heading", { name: "Tu inicio" })).toBeDefined();
    expect(screen.getByRole("link", { name: "Emitir código" })).toBeDefined();
    expect(screen.getByRole("link", { name: "Restablecer" })).toBeDefined();
    expect(dashboardPathForRoles(["BOARD", "TELLER"])).toBeUndefined();
  });

  it("uses the shared dashboard when no known single-role destination exists", async () => {
    renderApp(createFakeAuthClient(claimsFor({ roles: ["UNKNOWN"] })), { path: "/" });

    expect(await screen.findByRole("heading", { name: "Tu inicio" })).toBeDefined();
    expect(screen.queryByRole("link", { name: "Emitir código" })).toBeNull();
    expect(screen.queryByRole("link", { name: "Restablecer" })).toBeNull();
  });

  it("uses the shared dashboard when the user has no roles", async () => {
    renderApp(createFakeAuthClient(claimsFor({ roles: [] })), { path: "/" });

    expect(await screen.findByRole("heading", { name: "Tu inicio" })).toBeDefined();
    expect(screen.queryByRole("link", { name: "Emitir código" })).toBeNull();
    expect(screen.queryByRole("link", { name: "Restablecer" })).toBeNull();
  });
});

describe("sign out (B7 → A6) and expiry (B8)", () => {
  it("signs out of every device and lands on A6", async () => {
    const client = createFakeAuthClient(claimsFor());
    renderApp(client, { path: "/" });

    fireEvent.click(await screen.findByRole("button", { name: "Cerrar sesión" }));
    const dialog = await screen.findByRole("dialog", { name: "¿Cerrar sesión?" });
    fireEvent.click(within(dialog).getByRole("checkbox"));
    fireEvent.click(within(dialog).getByRole("button", { name: "Cerrar sesión" }));

    await waitFor(() => expect(client.signOut).toHaveBeenCalledWith("all"));
    expect(await screen.findByRole("heading", { name: "Cerraste sesión" })).toBeDefined();
  });

  it("keeps the user authenticated and explains when the server cannot revoke the session", async () => {
    const client = createFakeAuthClient(claimsFor());
    client.signOut.mockRejectedValueOnce(new Error("revoke failed"));
    renderApp(client, { path: "/" });

    fireEvent.click(await screen.findByRole("button", { name: "Cerrar sesión" }));
    const dialog = await screen.findByRole("dialog", { name: "¿Cerrar sesión?" });
    fireEvent.click(within(dialog).getByRole("button", { name: "Cerrar sesión" }));

    expect((await screen.findByRole("alert")).textContent).toContain(
      "No se pudo invalidar la sesión en el servidor. Sigues conectado; inténtalo de nuevo.",
    );
    expect(screen.getByRole("dialog", { name: "¿Cerrar sesión?" })).toBeDefined();
  });

  it("shows B8 when the session ends without a sign-out", async () => {
    const client = createFakeAuthClient(claimsFor());
    renderApp(client, { path: "/" });
    await screen.findByRole("heading", { name: "Panel de ventanilla" });

    act(() => client.expire());

    expect(await screen.findByRole("heading", { name: "Tu sesión terminó" })).toBeDefined();
    expect(screen.getByRole("button", { name: "Iniciar sesión de nuevo" })).toBeDefined();
  });
});

describe("guards (B9)", () => {
  it("blocks a member from the teller screen", async () => {
    renderApp(createFakeAuthClient(claimsFor({ roles: ["MEMBER"], memberId: "m-1" })), {
      path: "/activation-codes/new",
    });

    expect(
      await screen.findByRole("heading", { name: "No tienes acceso a esta sección" }),
    ).toBeDefined();
  });

  it("blocks a member from the teller dashboard", async () => {
    renderApp(createFakeAuthClient(claimsFor({ roles: ["MEMBER"] })), { path: "/teller" });

    expect(
      await screen.findByRole("heading", { name: "No tienes acceso a esta sección" }),
    ).toBeDefined();
  });

  it("blocks a board member without the required function", async () => {
    renderApp(createFakeAuthClient(claimsFor({ roles: ["BOARD"], functions: [] })), {
      path: "/staff/authenticator-resets",
    });

    expect(
      await screen.findByRole("heading", { name: "No tienes acceso a esta sección" }),
    ).toBeDefined();
  });
});

describe("issue activation code (B10)", () => {
  it("issues the code and shows it once with its expiry", async () => {
    const api = createFakeIdentityApi();
    renderApp(createFakeAuthClient(claimsFor()), {
      path: "/activation-codes/new",
      identityApi: api,
    });

    fireEvent.change(await screen.findByLabelText("Número de socio"), {
      target: { value: "001458" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Emitir código" }));

    expect(await screen.findByText("K8M4-P9X2")).toBeDefined();
    expect(api.issueActivationCode).toHaveBeenCalledWith("001458");
    expect(screen.getByText(/Vence el 01\/12\/2026 a las 10:15, en 72/)).toBeDefined();
    expect(screen.getByText(/Este código no se volverá a mostrar/)).toBeDefined();
  });

  it("explains an unknown member next to the field", async () => {
    const api = createFakeIdentityApi();
    api.issueActivationCode.mockRejectedValueOnce(new AuthError("MEMBER_NOT_FOUND"));
    renderApp(createFakeAuthClient(claimsFor()), {
      path: "/activation-codes/new",
      identityApi: api,
    });

    fireEvent.change(await screen.findByLabelText("Número de socio"), {
      target: { value: "9999" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Emitir código" }));

    expect(await screen.findByText(ERROR_MESSAGES_ES.MEMBER_NOT_FOUND)).toBeDefined();
  });
});

describe("reset second factor (B11)", () => {
  it("asks for confirmation before resetting", async () => {
    const api = createFakeIdentityApi();
    renderApp(createFakeAuthClient(claimsFor({ roles: ["BOARD"], functions: ["COMPLIANCE"] })), {
      path: "/staff/authenticator-resets",
      identityApi: api,
    });

    fireEvent.change(await screen.findByLabelText("Usuario institucional de la persona"), {
      target: { value: "COOP\\jvaldez" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Restablecer segundo factor" }));

    const dialog = await screen.findByRole("dialog", {
      name: "¿Restablecer el segundo factor de COOP\\jvaldez?",
    });
    expect(api.resetStaffAuthenticator).not.toHaveBeenCalled();
    fireEvent.click(within(dialog).getByRole("button", { name: "Sí, restablecer" }));

    await waitFor(() => expect(api.resetStaffAuthenticator).toHaveBeenCalledWith("COOP\\jvaldez"));
    expect(await screen.findByText(/Cerramos 2 sesiones abiertas/)).toBeDefined();
  });

  it("shows SAME_PERSON_NOT_ALLOWED next to the field", async () => {
    const api = createFakeIdentityApi();
    api.resetStaffAuthenticator.mockRejectedValueOnce(new AuthError("SAME_PERSON_NOT_ALLOWED"));
    renderApp(createFakeAuthClient(claimsFor({ roles: ["BOARD"], functions: ["PRESIDENT"] })), {
      path: "/staff/authenticator-resets",
      identityApi: api,
    });

    fireEvent.change(await screen.findByLabelText("Usuario institucional de la persona"), {
      target: { value: "COOP\\me" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Restablecer segundo factor" }));
    fireEvent.click(await screen.findByRole("button", { name: "Sí, restablecer" }));

    expect(await screen.findAllByText(ERROR_MESSAGES_ES.SAME_PERSON_NOT_ALLOWED)).not.toHaveLength(
      0,
    );
  });
});
