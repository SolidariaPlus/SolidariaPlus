import {
  test,
  expect,
  _electron as electron,
  type ElectronApplication,
  type Page,
} from "@playwright/test";
import { existsSync, mkdtempSync, readFileSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { startFakeGateway, type FakeRole } from "./fake-gateway";

const APP_PATH = join(__dirname, "../../out/main/index.js");

test.describe.serial("desktop client against a fake gateway", () => {
  let gateway: Awaited<ReturnType<typeof startFakeGateway>>;
  let userData: string;
  let app: ElectronApplication;
  let page: Page;

  const launch = async () => {
    app = await electron.launch({ args: [APP_PATH, `--user-data-dir=${userData}`] });
    page = await app.firstWindow();
  };

  const openSignInWindow = async () => {
    const opened = app.waitForEvent("window");
    await page.getByRole("button", { name: "Iniciar sesión" }).click();
    const signIn = await opened;
    await signIn.waitForLoadState();
    return signIn;
  };

  /** Ends the current session and signs in again with another role. */
  const signInAs = async (role: FakeRole) => {
    gateway.signInAs(role);
    await page.getByRole("button", { name: "Cerrar sesión" }).click();
    await page.getByRole("dialog").getByRole("button", { name: "Cerrar sesión" }).click();
    await expect(page.getByRole("heading", { name: "Cerraste sesión" })).toBeVisible();
    await app.close();
    await launch();
    const signIn = await openSignInWindow();
    await signIn.getByRole("link", { name: "Entrar" }).click({ noWaitAfter: true });
    await expect(page.getByRole("navigation", { name: "Principal" })).toBeVisible();
  };

  const section = (name: string) =>
    page.getByRole("navigation", { name: "Principal" }).getByRole("link", { name });

  /** Each section at the smallest window of the application and at a common one. */
  const expectNoSidewaysScroll = async (sections: string[]) => {
    for (const [width, height] of [
      [800, 600],
      [1280, 800],
    ] as const) {
      await app.evaluate(
        ({ BrowserWindow }, size) => {
          const window = BrowserWindow.getAllWindows()[0];
          window?.unmaximize();
          window?.setSize(size.width, size.height);
        },
        { width, height },
      );
      for (const name of sections) {
        await section(name).click();
        await expect(page.getByRole("heading", { level: 1 }).first()).toBeVisible();
        await expect(page.locator("[aria-busy]")).toHaveCount(0);
        const overflow = await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        );
        expect(overflow, `${name} at ${width}px`).toBeLessThanOrEqual(0);
      }
    }
  };

  test.beforeAll(async () => {
    gateway = await startFakeGateway();
    userData = mkdtempSync(join(tmpdir(), "solidaria-e2e-"));
    await launch();
  });

  test.afterAll(async () => {
    await app?.close();
    await gateway.close();
    rmSync(userData, { recursive: true, force: true });
  });

  test("gives the renderer the bridge and nothing of Node", async () => {
    await expect(page.getByRole("button", { name: "Iniciar sesión" })).toBeVisible();
    const globals = await page.evaluate(() => ({
      bridge: Object.keys((window as unknown as { solidaria: object }).solidaria).sort(),
      node: typeof (window as unknown as { require?: unknown }).require,
    }));
    expect(globals).toEqual({
      bridge: [
        "apiRequest",
        "getConfig",
        "onSessionChanged",
        "restoreSession",
        "signIn",
        "signOut",
      ],
      node: "undefined",
    });
  });

  test("allows a retry after closing the sign-in window", async () => {
    const signIn = await openSignInWindow();
    expect(await signIn.evaluate(() => "solidaria" in window)).toBe(false);
    await signIn.close();

    await expect(page.getByRole("button", { name: "Iniciar sesión" })).toBeEnabled();
  });

  test("signs in inside the application and stores the refresh token encrypted", async () => {
    const signIn = await openSignInWindow();
    // The window closes as soon as the redirect is intercepted.
    await signIn.getByRole("link", { name: "Entrar" }).click({ noWaitAfter: true });

    await expect(page.getByRole("heading", { name: "Panel de ventanilla" })).toBeVisible();
    const stored = join(userData, "solidaria.refresh_token");
    expect(existsSync(stored)).toBe(true);
    expect(readFileSync(stored).includes("refresh-e2e-secret")).toBe(false);
  });

  test("reads the members of MS-01 through the main process", async () => {
    await page.getByRole("link", { name: "Ver socios" }).click();

    await expect(page.getByText("000007")).toBeVisible();
    const call = gateway.requests.find((request) => request.path.endsWith("/graphql"));
    expect(call?.authorization).toMatch(/^Bearer /);
  });

  test("opens the savings account of a member and comes back with the keyboard", async () => {
    await page.keyboard.press("Control+2");
    // The members page has the same field: wait for the lookup page before typing.
    await expect(page.getByRole("heading", { level: 1, name: "Cuentas de ahorros" })).toBeVisible();
    await page.getByLabel("Número de socio").fill("7");
    await page.getByRole("button", { name: "Ver cuenta" }).click();

    await expect(page.getByRole("region", { name: "Saldo de la cuenta" })).toContainText("950,50");
    const call = gateway.requests.find((request) => request.path.includes("/core-savings/"));
    expect(call?.authorization).toMatch(/^Bearer /);
    await page.keyboard.press("Alt+ArrowLeft");
    await expect(page.getByRole("heading", { level: 1, name: "Cuentas de ahorros" })).toBeVisible();
    await page.keyboard.press("Control+1");
  });

  test("restores the session after reopening the application", async () => {
    await app.close();
    await launch();

    await expect(page.getByRole("heading", { name: "Panel de ventanilla" })).toBeVisible();
  });

  test("lets a teller collect dues at the window", async () => {
    await section("Ventanilla").click();
    // The home of the teller has the same field: wait for the window before typing.
    await expect(page.getByRole("heading", { level: 1, name: "Ventanilla" })).toBeVisible();
    await page.getByLabel("Número de socio").fill("7");
    await page.getByRole("button", { name: "Buscar" }).click();
    await expect(page.getByRole("checkbox", { name: /Cuota ordinaria/ })).toBeChecked();
    await page.getByLabel("Efectivo recibido").fill("5,00");
    await page.getByLabel("Efectivo recibido").press("Enter");
    await page
      .getByRole("dialog")
      .getByRole("button", { name: /^Cobrar/ })
      .click();

    await expect(page.getByRole("region", { name: "Comprobante 001-000008" })).toBeVisible();
    const call = gateway.requests.find((request) => request.path.includes("/teller-transactions/"));
    expect(call?.authorization).toMatch(/^Bearer /);
  });

  test("fits the teller screens in the window", async () => {
    await expectNoSidewaysScroll(["Ventanilla", "Operaciones", "Comprobantes"]);
    await section("Inicio").click();
  });

  test("signs out and forgets the session", async () => {
    await page.getByRole("button", { name: "Cerrar sesión" }).click();
    await page.getByRole("dialog").getByRole("button", { name: "Cerrar sesión" }).click();

    await expect(page.getByRole("heading", { name: "Cerraste sesión" })).toBeVisible();
    expect(existsSync(join(userData, "solidaria.refresh_token"))).toBe(false);
  });

  test("shows a member their balance and statement", async () => {
    gateway.signInAs("MEMBER");
    await app.close();
    await launch();
    const signIn = await openSignInWindow();
    await signIn.getByRole("link", { name: "Entrar" }).click({ noWaitAfter: true });

    await page.getByRole("link", { name: "Mi cuenta" }).click();
    await expect(page.getByRole("region", { name: "Saldo de la cuenta" })).toContainText("950,50");
    await expect(page.getByRole("table", { name: "Movimientos" })).toContainText("Saldo inicial");
  });

  test("shows a member their dues through the main process", async () => {
    await section("Mis cuotas").click();

    await expect(page.getByRole("table", { name: "Cuotas pendientes" })).toContainText("5,00");
    const call = gateway.requests.find((request) =>
      request.path.includes("/interest-and-contributions/"),
    );
    expect(call?.authorization).toMatch(/^Bearer /);
  });

  test("lets the board confirm an interest rate", async () => {
    await signInAs("BOARD");
    await section("Tasas de interés").click();
    await expect(page.getByRole("table", { name: "Historial de tasas" })).toContainText("3,65 %");

    await page.getByLabel("Tasa anual (%)").fill("4");
    await page.getByRole("button", { name: "Revisar tasa" }).click();
    await page.getByRole("dialog").getByRole("button", { name: "Fijar tasa" }).click();

    await expect(page.getByText(/rige desde el/)).toBeVisible();
  });

  test("reconciles the interest of a month for the accountant", async () => {
    await signInAs("ACCOUNTANT");
    await section("Conciliación").click();

    await expect(page.getByText("Cuadra", { exact: true })).toBeVisible();
  });

  test("lets a member take a withdrawal code and read a receipt", async () => {
    await signInAs("MEMBER");
    await section("Retirar").click();
    await page.getByRole("button", { name: "Generar código de retiro" }).click();
    await expect(page.getByText("481 027")).toBeVisible();

    await expectNoSidewaysScroll(["Retirar", "Comprobantes"]);
    await expect(page.getByRole("region", { name: "Comprobante 001-000008" })).toBeVisible();
  });

  test("lets the board authorize a reversal", async () => {
    await signInAs("BOARD");
    await section("Reversos").click();
    await page.getByRole("button", { name: "Revisar" }).first().click();
    const dialog = page.getByRole("dialog", { name: "¿Autorizar el reverso?" });
    await dialog.getByRole("button", { name: "Autorizar reverso" }).click();

    await expect(dialog).toBeHidden();
    await expectNoSidewaysScroll(["Reversos", "Operaciones"]);
  });
});
