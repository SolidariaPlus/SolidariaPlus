import { MemberApiError, memberErrorMessage } from "@solidariaplus/member-api";
import { cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { claimsFor, createFakeAuthClient } from "@solidariaplus/app-features/testing";
import { createFakeMemberApi, memberFor } from "./testing";
import { renderMembers as renderApp } from "./test/render-members";

afterEach(() => {
  cleanup();
  sessionStorage.clear();
});

const board = () => createFakeAuthClient(claimsFor({ roles: ["BOARD"] }));
const teller = () => createFakeAuthClient(claimsFor());
const memberId = memberFor().memberId;

describe("dashboards with the member register", () => {
  it("shows the live counts to the board", async () => {
    renderApp(board(), { path: "/board" });

    expect(await screen.findByText("12")).toBeDefined();
    expect(screen.getByRole("heading", { name: "Candidatos pendientes" })).toBeDefined();
  });

  it("shows the teller the three actions without the counts", async () => {
    const api = createFakeMemberApi();
    renderApp(teller(), { path: "/teller", memberApi: api });

    expect((await screen.findByRole("link", { name: "Ver socios" })).getAttribute("href")).toBe(
      "/members",
    );
    expect(screen.getByRole("link", { name: "Registrar" }).getAttribute("href")).toBe(
      "/members/new",
    );
    expect(screen.getByRole("link", { name: "Emitir código" })).toBeDefined();
    expect(screen.queryByRole("heading", { name: "Candidatos pendientes" })).toBeNull();
    expect(api.countMembers).not.toHaveBeenCalled();
  });

  it("shows accounting only the placeholder for future modules", async () => {
    renderApp(createFakeAuthClient(claimsFor({ roles: ["ACCOUNTANT"] })), { path: "/accounting" });

    expect(await screen.findByText("Tus módulos aparecerán aquí")).toBeDefined();
    expect(screen.queryByRole("heading", { name: "Consultar un socio" })).toBeNull();
    expect(screen.queryByRole("link", { name: "Ver socios" })).toBeNull();
  });

  it("does not open a member record to accounting", async () => {
    renderApp(createFakeAuthClient(claimsFor({ roles: ["ACCOUNTANT"] })), {
      path: `/members/${memberId}`,
    });

    expect(
      await screen.findByRole("heading", { name: "No tienes acceso a esta sección" }),
    ).toBeDefined();
  });

  it("shows a member their own membership", async () => {
    const api = createFakeMemberApi();
    renderApp(createFakeAuthClient(claimsFor({ roles: ["MEMBER"] })), {
      path: "/member",
      memberApi: api,
    });

    expect(await screen.findByRole("heading", { name: "Socio 000007" })).toBeDefined();
    expect(api.getMyMembership).toHaveBeenCalled();
    expect(api.countMembers).not.toHaveBeenCalled();
  });

  it("explains an unreachable service and retries", async () => {
    const api = createFakeMemberApi();
    api.countMembers.mockRejectedValueOnce(new MemberApiError("network_error"));
    renderApp(board(), { path: "/board", memberApi: api });

    fireEvent.click(await screen.findByRole("button", { name: "Reintentar" }));

    expect(await screen.findByText("12")).toBeDefined();
  });
});

describe("member register", () => {
  it("lists members and filters by status from the address", async () => {
    const api = createFakeMemberApi();
    renderApp(teller(), { path: "/members", memberApi: api });

    expect(await screen.findByRole("link", { name: "000007" })).toBeDefined();
    fireEvent.change(screen.getByLabelText("Estado"), { target: { value: "ACTIVE" } });

    await waitFor(() =>
      expect(api.listMembers).toHaveBeenLastCalledWith(
        expect.objectContaining({ status: "ACTIVE" }),
      ),
    );
  });

  it("does not open the register to a member", async () => {
    renderApp(createFakeAuthClient(claimsFor({ roles: ["MEMBER"] })), { path: "/members" });

    expect(
      await screen.findByRole("heading", { name: "No tienes acceso a esta sección" }),
    ).toBeDefined();
  });

  it("registers a candidate and shows an invalid identity number next to its field", async () => {
    const api = createFakeMemberApi();
    api.registerCandidate.mockRejectedValueOnce(new MemberApiError("IDENTITY_NUMBER_INVALID"));
    renderApp(teller(), { path: "/members/new", memberApi: api });
    const type = (label: string, value: string) =>
      fireEvent.change(screen.getByLabelText(label), { target: { value } });
    await screen.findByLabelText("Cédula");
    type("Nombres y apellidos", "Persona Sintética");
    type("Cédula", "1710034065");
    type("Fecha de nacimiento", "1990-01-02");
    type("Teléfono", "0990000000");
    type("Correo electrónico", "persona@example.ec");
    type("Dirección", "Calle 1");
    type("Evidencia del vínculo común", "Rol de pagos");
    const submit = screen.getByRole("button", { name: "Registrar candidato" });

    fireEvent.click(submit);
    expect(
      await screen.findByText(memberErrorMessage(new MemberApiError("IDENTITY_NUMBER_INVALID"))),
    ).toBeDefined();
    fireEvent.click(submit);

    expect(await screen.findByText("Candidato 000007 registrado")).toBeDefined();
    expect(api.registerCandidate).toHaveBeenLastCalledWith(
      expect.objectContaining({ identityNumber: "1710034065", bondType: "COMMON_EMPLOYER" }),
    );
  });
});

describe("member record", () => {
  it("lets the Board admit a candidate", async () => {
    const api = createFakeMemberApi();
    renderApp(board(), { path: `/members/${memberId}`, memberApi: api });

    fireEvent.change(await screen.findByLabelText("Número de certificado de aportación"), {
      target: { value: "15" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Admitir" }));

    expect(await screen.findByText(/Candidato admitido/)).toBeDefined();
    expect(api.admitMember).toHaveBeenCalledWith(
      expect.objectContaining({ memberId, certificateNumber: 15 }),
    );
  });

  it("confirms before excluding", async () => {
    const api = createFakeMemberApi(memberFor({ status: "ACTIVE", certificateNumber: 15 }));
    renderApp(board(), { path: `/members/${memberId}`, memberApi: api });

    fireEvent.change(await screen.findByLabelText("Número de acta de la Asamblea"), {
      target: { value: "AG-1" },
    });
    fireEvent.change(screen.getByLabelText("Fecha del acta"), { target: { value: "2026-11-01" } });
    fireEvent.click(screen.getByRole("button", { name: "Excluir" }));
    const dialog = await screen.findByRole("dialog");
    expect(api.excludeMember).not.toHaveBeenCalled();
    fireEvent.click(within(dialog).getByRole("button", { name: "Sí, excluir" }));

    await waitFor(() => expect(api.excludeMember).toHaveBeenCalledOnce());
  });

  it("offers the teller the activation code of an active member, without Board decisions", async () => {
    const api = createFakeMemberApi(memberFor({ status: "ACTIVE", certificateNumber: 15 }));
    renderApp(teller(), { path: `/members/${memberId}`, memberApi: api });

    fireEvent.click(await screen.findByRole("link", { name: "Emitir código de activación" }));

    expect(await screen.findByDisplayValue("000007")).toBeDefined();
  });
});
