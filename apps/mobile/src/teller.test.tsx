import { TellerApiError } from "@solidariaplus/teller-api";
import { act, fireEvent, render, screen } from "@testing-library/react-native";
import { AppProviders } from "./App";
import {
  fakeDuesApi,
  fakeMemberApi,
  fakeSavingsApi,
  fakeSession,
  fakeTellerApi,
  receipt,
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

async function renderApp(tellerApi = fakeTellerApi()) {
  await render(
    <AppProviders
      session={fakeSession().session}
      memberApi={fakeMemberApi()}
      savingsApi={fakeSavingsApi()}
      contributionsApi={fakeDuesApi()}
      tellerApi={tellerApi}
    />,
  );
  return tellerApi;
}

const openReceipts = async () => fireEvent.press(await screen.findByTestId("tab-comprobantes"));
const press = async (name: string | RegExp) =>
  fireEvent.press(await screen.findByRole("button", { name }));

beforeEach(() => {
  mockStored.clear();
  // A balance that was left visible, so that amounts can be read.
  mockStored.set("solidaria.balance_hidden", "false");
});

describe("member receipts (MS-08)", () => {
  it("lists them with what left the account marked", async () => {
    await renderApp();
    await openReceipts();

    expect(await screen.findByRole("button", { name: /Retiro, −.*80,00/ })).toBeTruthy();
    expect(screen.getByRole("button", { name: /Cobro de cuotas, \$.*35,00/ })).toBeTruthy();
  });

  it("shows one and checks it against the association", async () => {
    const tellerApi = await renderApp();
    await openReceipts();

    await press(/Cobro de cuotas/);

    expect(await screen.findByText("Verificado con la asociación")).toBeTruthy();
    expect(screen.getByLabelText("Folio: 001-000008")).toBeTruthy();
    expect(screen.getByLabelText(/Cuota ordinaria: .*35,00/)).toBeTruthy();
    expect(tellerApi.verifyReceipt).toHaveBeenCalledWith("001-000008", 3500, "9f3a5c1e");
  });

  it("warns about a receipt that does not match", async () => {
    await renderApp(fakeTellerApi({ verifyReceipt: jest.fn(async () => false) }));
    await openReceipts();

    await press(/Cobro de cuotas/);

    expect(await screen.findByText(/no coincide con los registros/)).toBeTruthy();
  });

  it("loads the older ones on demand", async () => {
    const older = receipt({ transactionId: "transaction-3", folio: "001-000001", total: 100 });
    const listMyReceipts = jest.fn(async (after?: string) =>
      after
        ? { nodes: [older], endCursor: undefined, hasNextPage: false }
        : { nodes: [receipt()], endCursor: "cursor-1", hasNextPage: true },
    );
    await renderApp(fakeTellerApi({ listMyReceipts }));
    await openReceipts();

    await press("Ver más");

    expect(await screen.findByRole("button", { name: /1,00/ })).toBeTruthy();
    expect(screen.getByRole("button", { name: /35,00/ })).toBeTruthy();
    expect(listMyReceipts).toHaveBeenLastCalledWith("cursor-1");
  });

  it("says when there is none, and offers to retry a failure", async () => {
    const listMyReceipts = jest.fn(async () => ({
      nodes: [],
      endCursor: undefined,
      hasNextPage: false,
    }));
    // The home tab asks too: it fails until the service is back.
    listMyReceipts.mockRejectedValue(new TellerApiError("network_error"));
    await renderApp(fakeTellerApi({ listMyReceipts }));
    await openReceipts();

    const retry = await screen.findByRole("button", { name: "Reintentar comprobantes" });
    listMyReceipts.mockResolvedValue({ nodes: [], endCursor: undefined, hasNextPage: false });
    await fireEvent.press(retry);

    expect(await screen.findByText("Aún no tienes comprobantes")).toBeTruthy();
  });
});

describe("receipts around the app (MS-08)", () => {
  it("shows the latest receipt on the home tab", async () => {
    await renderApp();

    expect(await screen.findByText("Último comprobante")).toBeTruthy();
    await press(/Retiro, −.*80,00/);
    expect(await screen.findByLabelText("Folio: 001-000009")).toBeTruthy();
  });

  it("masks every amount of a receipt while amounts are hidden", async () => {
    mockStored.set("solidaria.balance_hidden", "true");
    await renderApp();
    await openReceipts();

    await press(/Cobro de cuotas, monto oculto/);

    expect(await screen.findByLabelText("Cuota ordinaria: monto oculto")).toBeTruthy();
    expect(screen.getByLabelText("Total: monto oculto")).toBeTruthy();
    expect(screen.queryByText(/35,00/)).toBeNull();
  });
});

describe("withdrawal code (MS-08)", () => {
  async function openWithdrawal(tellerApi = fakeTellerApi()) {
    await renderApp(tellerApi);
    await press("Retirar en ventanilla");
    return tellerApi;
  }

  it("is generated only when asked and can be hidden", async () => {
    const tellerApi = await openWithdrawal();
    expect(tellerApi.issueWithdrawalCode).not.toHaveBeenCalled();

    await press("Generar código de retiro");

    expect(await screen.findByLabelText("Tu código de retiro: 4 8 1 0 2 7")).toBeTruthy();
    await press("Ocultar código");
    expect(screen.queryByText("481 027")).toBeNull();
  });

  it("expires on screen and can be generated again", async () => {
    const expired = jest.fn(async () => ({ code: "481027", expiresAt: new Date(Date.now() - 1) }));
    await openWithdrawal(fakeTellerApi({ issueWithdrawalCode: expired }));

    await press("Generar código de retiro");

    expect(await screen.findByText("El código venció")).toBeTruthy();
    expect(screen.queryByText("481 027")).toBeNull();
    await press("Generar otro código");
    expect(expired).toHaveBeenCalledTimes(2);
  });

  it("counts down while it lives", async () => {
    await openWithdrawal();
    await press("Generar código de retiro");
    await screen.findByText("Vence en 2:00");

    const later = Date.now() + 61_000;
    const clock = jest.spyOn(Date, "now").mockReturnValue(later);
    await act(() => new Promise<void>((resolve) => setTimeout(resolve, 700)));

    expect(screen.getByText("Vence en 0:59")).toBeTruthy();
    clock.mockRestore();
  });

  it("explains a block after three wrong codes", async () => {
    const blocked = jest.fn(async () => {
      throw new TellerApiError("RATE_LIMITED");
    });
    await openWithdrawal(fakeTellerApi({ issueWithdrawalCode: blocked }));

    await press("Generar código de retiro");

    expect(await screen.findByText(/Vuelve a probar en 15 minutos/)).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Generar/ })).toBeNull();
  });
});
