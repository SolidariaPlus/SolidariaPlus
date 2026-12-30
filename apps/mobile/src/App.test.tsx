import { MemberApiError } from "@solidariaplus/member-api";
import { SavingsApiError } from "@solidariaplus/savings-api";
import { act, fireEvent, render, screen, waitFor } from "@testing-library/react-native";
import * as WebBrowser from "expo-web-browser";
import { AppProviders } from "./App";
import { SignInCancelled } from "./auth/platform-adapter";
import {
  claims,
  fakeDuesApi,
  fakeMemberApi,
  fakeSavingsApi,
  fakeSession,
  fakeTellerApi,
  member,
  offline,
  savingsAccount,
} from "./test/fakes";

jest.mock(
  "react-native-safe-area-context",
  () =>
    jest.requireActual<{ default: unknown }>("react-native-safe-area-context/jest/mock").default,
);
const mockStored = new Map<string, string>();
jest.mock("expo-secure-store", () => ({
  getItemAsync: jest.fn(async (key: string) => mockStored.get(key) ?? null),
  setItemAsync: jest.fn(async (key: string, value: string) => void mockStored.set(key, value)),
  deleteItemAsync: jest.fn(async (key: string) => void mockStored.delete(key)),
}));
jest.mock("@react-native-community/datetimepicker", () => {
  const { View } = jest.requireActual<typeof import("react-native")>("react-native");
  return { __esModule: true, default: (props: object) => <View {...props} /> };
});
jest.mock("expo-web-browser", () => ({ openBrowserAsync: jest.fn(async () => undefined) }));

async function renderApp(
  { session }: ReturnType<typeof fakeSession> = fakeSession(),
  memberApi = fakeMemberApi(),
  savingsApi = fakeSavingsApi(),
  contributionsApi = fakeDuesApi(),
) {
  await render(
    <AppProviders
      session={session}
      memberApi={memberApi}
      savingsApi={savingsApi}
      contributionsApi={contributionsApi}
      tellerApi={fakeTellerApi()}
    />,
  );
  return { session, memberApi, savingsApi, contributionsApi };
}

beforeEach(() => mockStored.clear());

const openTab = async (name: "ahorros" | "perfil" | "inicio") => {
  await fireEvent.press(await screen.findByTestId(`tab-${name}`));
};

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
    await openTab("perfil");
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

describe("member profile", () => {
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
    await openTab("perfil");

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

      await openTab("perfil");
      await screen.findByText("Mismo empleador");

      expect(screen.queryByRole("button", { name: "Descargar certificado" })).toBeNull();
    },
  );

  it("requests the certificate link and opens it", async () => {
    await renderApp();
    await openTab("perfil");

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
    memberApi.getMyMembership.mockRejectedValueOnce(new MemberApiError("network_error"));
    await renderApp(fakeSession(), memberApi);
    await openTab("perfil");

    await fireEvent.press(await screen.findByRole("button", { name: "Reintentar" }));

    expect(await screen.findByText("Mismo empleador")).toBeTruthy();
  });

  it("keeps the previous data when a refresh fails", async () => {
    const { memberApi } = await renderApp();
    await openTab("perfil");
    await screen.findByText("Mismo empleador");
    memberApi.getMyMembership.mockRejectedValueOnce(new MemberApiError("network_error"));

    const { refreshControl } = screen.getByTestId("membership-scroll").props;
    await act(async () => refreshControl.props.onRefresh());

    await waitFor(() =>
      expect(screen.getByText("No pudimos conectar con el servicio de socios.")).toBeTruthy(),
    );
    expect(screen.getByText("Mismo empleador")).toBeTruthy();
  });
});

describe("member home", () => {
  it("shows the available balance, the recent movements and the deposit notice", async () => {
    await renderApp();

    expect(await screen.findByText(/120,00/)).toBeTruthy();
    expect(screen.getByText("Retiro o débito")).toBeTruthy();
    expect(screen.getByText(/no están cubiertos por el seguro/)).toBeTruthy();
    expect(screen.getByText(/ABC123/)).toBeTruthy();
  });

  it("hides every amount and remembers the choice", async () => {
    await renderApp();
    await screen.findByText(/120,00/);

    await fireEvent.press(screen.getByRole("button", { name: "Ocultar saldo" }));

    expect(screen.queryByText(/120,00/)).toBeNull();
    expect(screen.queryByText(/20,00/)).toBeNull();
    expect(screen.getByLabelText("Saldo disponible: monto oculto")).toBeTruthy();
    expect([...mockStored.values()]).toContain("true");
  });

  it("starts hidden when the member chose so before", async () => {
    mockStored.set("solidaria.balance_hidden", "true");
    await renderApp();

    expect(await screen.findByRole("button", { name: "Mostrar saldo" })).toBeTruthy();
    expect(screen.queryByText(/120,00/)).toBeNull();
  });

  it("explains that there is no account yet, and asks again on request", async () => {
    const savingsApi = fakeSavingsApi();
    savingsApi.getMyAccount.mockRejectedValueOnce(new SavingsApiError("ACCOUNT_NOT_FOUND"));
    await renderApp(fakeSession(), fakeMemberApi(), savingsApi);

    await fireEvent.press(await screen.findByRole("button", { name: "Volver a consultar" }));

    expect(await screen.findByText(/120,00/)).toBeTruthy();
  });

  it("says why the member cannot move money", async () => {
    await renderApp(
      fakeSession(),
      fakeMemberApi({
        getMyMembership: jest.fn(async () =>
          member({
            eligibility: {
              ...member().eligibility,
              canTransact: false,
              restrictions: ["SUSPENDED"],
            },
          }),
        ),
      }),
    );

    expect(await screen.findByText(/Motivo: membresía suspendida/)).toBeTruthy();
  });

  it("reports a membership failure without hiding the balance", async () => {
    const memberApi = fakeMemberApi();
    memberApi.getMyMembership.mockRejectedValueOnce(new MemberApiError("network_error"));
    await renderApp(fakeSession(), memberApi);

    await fireEvent.press(await screen.findByRole("button", { name: "Reintentar membresía" }));

    expect(await screen.findByText("Socio 000042")).toBeTruthy();
    expect(screen.getByText(/120,00/)).toBeTruthy();
  });

  it("reports an outage once and keeps the last known balance", async () => {
    const { savingsApi } = await renderApp();
    await screen.findByText(/120,00/);
    savingsApi.getMyAccount.mockRejectedValue(new SavingsApiError("server_error"));
    savingsApi.getStatement.mockRejectedValue(new SavingsApiError("server_error"));

    const { refreshControl } = screen.getByTestId("home-scroll").props;
    await act(async () => refreshControl.props.onRefresh());

    expect(
      await screen.findAllByText("El servicio de ahorros no está disponible por el momento."),
    ).toHaveLength(1);
    expect(screen.getByText(/120,00/)).toBeTruthy();
  });

  it("opens the statement from the recent movements", async () => {
    await renderApp();

    await fireEvent.press(await screen.findByRole("button", { name: "Ver estado de cuenta" }));

    expect(await screen.findByText("Saldo final del periodo")).toBeTruthy();
  });
});

describe("savings statement", () => {
  const openSavings = async (savingsApi = fakeSavingsApi()) => {
    await renderApp(fakeSession(), fakeMemberApi(), savingsApi);
    await openTab("ahorros");
    await screen.findByText("Saldo final del periodo");
    return savingsApi;
  };

  it("lists the movements of the current month with the balances", async () => {
    await openSavings();

    expect(screen.getByText("Saldo inicial del periodo")).toBeTruthy();
    expect(screen.getByText("11/03/2026")).toBeTruthy();
    expect(screen.getByText("10/03/2026")).toBeTruthy();
  });

  it("shows the detail of a movement", async () => {
    await openSavings();
    const [row] = screen.getAllByRole("button", { name: /Depósito o abono/ }).slice(-1);

    await fireEvent.press(row!);

    expect(screen.getByText("Saldo después del movimiento")).toBeTruthy();
    expect(screen.getByText("DEP-WINDOW")).toBeTruthy();
    expect(screen.getByText("movement-1")).toBeTruthy();

    await fireEvent.press(screen.getByRole("button", { name: "Entendido" }));
    expect(screen.queryByText("movement-1")).toBeNull();
  });

  it("asks for the chosen period, including a custom one", async () => {
    const savingsApi = await openSavings();
    savingsApi.getStatement.mockClear();

    await fireEvent.press(screen.getByRole("button", { name: "Mes anterior" }));
    await waitFor(() => expect(savingsApi.getStatement).toHaveBeenCalledTimes(1));

    await fireEvent.press(screen.getByRole("button", { name: "Personalizado" }));
    await fireEvent.press(screen.getByRole("button", { name: /^Desde/ }));
    await fireEvent(screen.getByTestId("date-picker"), "valueChange", {}, new Date(2026, 0, 2));

    await waitFor(() =>
      expect(savingsApi.getStatement).toHaveBeenLastCalledWith(
        "account-abc123",
        expect.objectContaining({ from: "2026-01-02" }),
      ),
    );
  });

  it("says when a period has no movements", async () => {
    await openSavings(
      fakeSavingsApi({
        getStatement: jest.fn(async () => ({
          openingBalance: 0,
          closingBalance: 0,
          movements: [],
        })),
      }),
    );

    expect(screen.getByText(/No hubo movimientos en este periodo/)).toBeTruthy();
  });

  it("offers to retry a failed statement", async () => {
    const savingsApi = fakeSavingsApi({
      getMyAccount: jest.fn(async () => savingsAccount({ heldBalance: 0 })),
    });
    savingsApi.getStatement.mockRejectedValue(new SavingsApiError("DEPENDENCY_UNAVAILABLE"));
    await renderApp(fakeSession(), fakeMemberApi(), savingsApi);
    await openTab("ahorros");

    expect(
      (await screen.findAllByText("El servicio de ahorros no está disponible por el momento."))
        .length,
    ).toBeGreaterThan(0);
  });
});
