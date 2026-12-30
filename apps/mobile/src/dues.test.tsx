import { ContributionsApiError } from "@solidariaplus/contributions-api";
import { fireEvent, render, screen, waitFor } from "@testing-library/react-native";
import { AppProviders } from "./App";
import {
  fakeDuesApi,
  fakeMemberApi,
  fakeSavingsApi,
  fakeSession,
  fakeTellerApi,
  memberDues,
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

async function renderApp(contributionsApi = fakeDuesApi()) {
  await render(
    <AppProviders
      session={fakeSession().session}
      memberApi={fakeMemberApi()}
      savingsApi={fakeSavingsApi()}
      contributionsApi={contributionsApi}
      tellerApi={fakeTellerApi()}
    />,
  );
  return contributionsApi;
}

const openDues = async () => fireEvent.press(await screen.findByTestId("tab-cuotas"));
const text = (value: RegExp) => screen.findAllByText(value);

beforeEach(() => mockStored.clear());

describe("member dues (MS-04)", () => {
  it("summarises the dues and the arrears on the home tab", async () => {
    await renderApp();

    const card = await screen.findByRole("button", { name: /Cuotas por pagar: .*12,50/ });
    expect(
      await text(/En mora: 1 cuota vencida por .*5,00, en mora desde el 21\/01\/2026/),
    ).not.toHaveLength(0);

    await fireEvent.press(card);
    expect(await screen.findByText("Por pagar")).toBeTruthy();
  });

  it("lists what is owed, late dues first, and shows the detail of one", async () => {
    await renderApp();
    await openDues();

    expect(await screen.findByText("Cuota de enero de 2026")).toBeTruthy();
    expect(screen.getByText("Venció el 15/01/2026")).toBeTruthy();
    expect(screen.getByText("Vence el 15/02/2099")).toBeTruthy();

    await fireEvent.press(
      screen.getByRole("button", { name: /Cuota extraordinaria, acta ASM-2026\/001/ }),
    );

    expect(await screen.findByLabelText(/Ya pagado: .*2,50/)).toBeTruthy();
    expect(screen.getByLabelText("Fecha del acta: 10/01/2026")).toBeTruthy();
  });

  it("hides the amounts, and remembers it", async () => {
    await renderApp();
    await openDues();

    await fireEvent.press(await screen.findByRole("button", { name: "Ocultar montos" }));

    expect(await screen.findByLabelText("Total pendiente: monto oculto")).toBeTruthy();
    expect(screen.queryByText(/12,50/)).toBeNull();
    await waitFor(() => expect([...mockStored.values()]).toContain("true"));
  });

  it("says when nothing is owed", async () => {
    const paid = memberDues({
      dues: [],
      totalOutstanding: 0,
      arrears: { inArrears: false, overdueDuesCount: 0, overdueAmount: 0, since: undefined },
    });
    await renderApp(fakeDuesApi({ getMyDues: jest.fn(async () => paid) }));
    await openDues();

    expect(await screen.findByText("Sin cuotas pendientes")).toBeTruthy();
    expect(screen.queryByText(/En mora/)).toBeNull();
  });

  it("offers to retry when the service does not answer", async () => {
    const getMyDues = jest.fn(async () => memberDues());
    getMyDues.mockRejectedValue(new ContributionsApiError("network_error"));
    await renderApp(fakeDuesApi({ getMyDues }));
    await openDues();

    const message = "No pudimos conectar con el servicio de cuotas e intereses.";
    expect(await screen.findAllByText(message)).not.toHaveLength(0);

    getMyDues.mockResolvedValue(memberDues());
    await fireEvent.press(screen.getAllByRole("button", { name: "Reintentar cuotas" }).at(-1)!);

    expect(await screen.findByText("Cuota de enero de 2026")).toBeTruthy();
  });

  it("explains that a member just admitted has no dues yet", async () => {
    const getMyDues = jest.fn(async () => {
      throw new ContributionsApiError("MEMBER_NOT_FOUND");
    });
    await renderApp(fakeDuesApi({ getMyDues }));
    await openDues();

    expect(await screen.findAllByText("Todavía no tenemos tus cuotas")).not.toHaveLength(0);
  });
});
