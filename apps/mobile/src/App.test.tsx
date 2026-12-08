import { MemberApiError } from "@solidariaplus/member-api";
import { act, fireEvent, render, screen, waitFor } from "@testing-library/react-native";
import * as WebBrowser from "expo-web-browser";
import { AppProviders } from "./App";
import { SignInCancelled } from "./auth/platform-adapter";
import { claims, fakeMemberApi, fakeSession, member, offline } from "./test/fakes";

jest.mock(
  "react-native-safe-area-context",
  () =>
    jest.requireActual<{ default: unknown }>("react-native-safe-area-context/jest/mock").default,
);
jest.mock("expo-web-browser", () => ({ openBrowserAsync: jest.fn(async () => undefined) }));

async function renderApp(
  { session }: ReturnType<typeof fakeSession> = fakeSession(),
  memberApi = fakeMemberApi(),
) {
  await render(<AppProviders session={session} memberApi={memberApi} />);
  return { session, memberApi };
}

const anonymous = () => fakeSession({ restoreSession: jest.fn(async () => undefined) });

describe("session", () => {
  it("offers to sign in when there is no stored session", async () => {
    const { session } = await renderApp(anonymous());

    await fireEvent.press(await screen.findByRole("button", { name: "Iniciar sesión" }));

    expect(session.client.signIn).toHaveBeenCalled();
    expect(await screen.findByText("Socio 000042")).toBeTruthy();
  });

  it("returns to the start without an error when the browser is closed", async () => {
    const fake = anonymous();
    fake.session.client.completeSignIn.mockRejectedValue(new SignInCancelled());
    await renderApp(fake);

    await fireEvent.press(await screen.findByRole("button", { name: "Iniciar sesión" }));

    expect(await screen.findByText("Tu caja en el teléfono")).toBeTruthy();
  });

  it("explains a failed sign-in", async () => {
    const fake = anonymous();
    fake.session.client.completeSignIn.mockRejectedValue(offline());
    await renderApp(fake);

    await fireEvent.press(await screen.findByRole("button", { name: "Iniciar sesión" }));

    expect(await screen.findByText("No pudimos completar el inicio de sesión")).toBeTruthy();
  });

  it("completes a sign-in that Android interrupted", async () => {
    const fake = fakeSession();
    fake.session.takeInitialRedirect.mockResolvedValue(true);

    const { session } = await renderApp(fake);

    expect(await screen.findByText("Socio 000042")).toBeTruthy();
    expect(session.client.completeSignIn).toHaveBeenCalledTimes(1);
    expect(session.client.restoreSession).not.toHaveBeenCalled();
  });

  it("reports a lost connection while restoring, and recovers", async () => {
    const fake = fakeSession();
    fake.session.client.restoreSession.mockRejectedValueOnce(offline());
    await renderApp(fake);

    await fireEvent.press(await screen.findByRole("button", { name: "Reintentar" }));

    expect(await screen.findByText("Socio 000042")).toBeTruthy();
  });

  it.each([
    [true, "Sin conexión"],
    [false, "Tu sesión terminó"],
  ])("tells a lost connection from an expired session (stored: %s)", async (stored, title) => {
    const fake = fakeSession();
    fake.session.hasStoredSession.mockResolvedValue(stored);
    await renderApp(fake);
    await screen.findByText("Socio 000042");

    await act(async () => fake.loseToken());

    expect(await screen.findByText(title)).toBeTruthy();
  });

  it("keeps members only", async () => {
    const { memberApi } = await renderApp(
      fakeSession({ restoreSession: jest.fn(async () => claims(["TELLER"])) }),
    );

    expect(await screen.findByText("No tienes acceso a esta aplicación")).toBeTruthy();
    expect(memberApi.getMyMembership).not.toHaveBeenCalled();
  });
});

describe("sign-out", () => {
  const openSheet = async () => {
    await screen.findByText("Socio 000042");
    await fireEvent.press(screen.getByRole("button", { name: "Cerrar sesión" }));
  };
  // The header button comes first; the confirmation of the sheet is the last one.
  const confirm = async () => {
    const buttons = screen.getAllByRole("button", { name: "Cerrar sesión" });
    await fireEvent.press(buttons[buttons.length - 1]!);
  };

  it("revokes every session and ends the browser one", async () => {
    const { session } = await renderApp();
    await openSheet();

    await fireEvent(screen.getByRole("switch"), "valueChange", true);
    await confirm();

    expect(await screen.findByText("Cerraste sesión")).toBeTruthy();
    expect(session.client.signOut).toHaveBeenCalledWith("all");
    expect(session.endBrowserSession).toHaveBeenCalled();
  });

  it("stays signed in when the server does not confirm", async () => {
    const fake = fakeSession({ signOut: jest.fn(async () => Promise.reject(offline())) });
    const { session } = await renderApp(fake);
    await openSheet();

    await confirm();

    expect(await screen.findByText(/Sigues conectado/)).toBeTruthy();
    expect(session.endBrowserSession).not.toHaveBeenCalled();
  });
});

describe("member home", () => {
  it("shows the register data and the rights in force", async () => {
    await renderApp(
      fakeSession(),
      fakeMemberApi({
        getMyMembership: jest.fn(async () =>
          member({
            status: "SUSPENDED",
            eligibility: {
              ...member().eligibility,
              restrictions: ["SUSPENDED", "CONTRIBUTION_ARREARS"],
            },
          }),
        ),
      }),
    );

    expect(await screen.findByText("Suspendido")).toBeTruthy();
    expect(screen.getByText("Mismo empleador")).toBeTruthy();
    expect(screen.getByText("05/03/2026")).toBeTruthy();
    expect(screen.getByText("Membresía suspendida, Aportes atrasados")).toBeTruthy();
  });

  it.each(["PENDING", "SUSPENDED", "EXCLUDED", "WITHDRAWN"] as const)(
    "hides the certificate of a %s member",
    async (status) => {
      await renderApp(
        fakeSession(),
        fakeMemberApi({ getMyMembership: jest.fn(async () => member({ status })) }),
      );

      await screen.findByText("Socio 000042");

      expect(screen.queryByRole("button", { name: "Descargar certificado" })).toBeNull();
    },
  );

  it("requests the certificate link and opens it", async () => {
    await renderApp();

    await fireEvent.press(await screen.findByRole("button", { name: "Descargar certificado" }));
    await fireEvent.press(await screen.findByRole("button", { name: "Abrir certificado" }));

    expect(screen.getByText("El enlace vence en 5 minutos.")).toBeTruthy();
    expect(screen.getByText(/no constituyen capital social/)).toBeTruthy();
    expect(WebBrowser.openBrowserAsync).toHaveBeenCalledWith(
      "https://files.example/certificate.pdf",
    );
  });

  it("offers to retry when the membership cannot be loaded", async () => {
    const memberApi = fakeMemberApi();
    memberApi.getMyMembership.mockRejectedValueOnce(new MemberApiError("network_error"));
    await renderApp(fakeSession(), memberApi);

    await fireEvent.press(await screen.findByRole("button", { name: "Reintentar" }));

    expect(await screen.findByText("Socio 000042")).toBeTruthy();
  });

  it("keeps the previous data when a refresh fails", async () => {
    const { memberApi } = await renderApp();
    await screen.findByText("Socio 000042");
    memberApi.getMyMembership.mockRejectedValueOnce(new MemberApiError("network_error"));

    const { refreshControl } = screen.getByTestId("membership-scroll").props;
    await act(async () => refreshControl.props.onRefresh());

    await waitFor(() =>
      expect(screen.getByText("No pudimos conectar con el servicio de socios.")).toBeTruthy(),
    );
    expect(screen.getByText("Socio 000042")).toBeTruthy();
  });
});
