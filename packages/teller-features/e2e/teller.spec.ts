import { expect, test, type Locator, type Page } from "@playwright/test";

test.skip(!!process.env["BASE_URL"], "needs the fake gateway or credentials of each role");

async function signIn(page: Page, link: string) {
  await page.goto("/");
  await page.getByRole("link", { name: link, exact: true }).click();
}

async function tabTo(page: Page, target: Locator) {
  await expect(target).toBeVisible();
  for (let presses = 0; presses < 40; presses += 1) {
    if (await target.evaluate((element) => element === document.activeElement)) return;
    await page.keyboard.press("Tab");
  }
  await expect(target).toBeFocused();
}

test("a teller collects the dues of a member with the keyboard", async ({ page }) => {
  await signIn(page, "Entrar");
  await page.getByRole("link", { name: "Abrir ventanilla" }).click();

  const number = page.getByLabel("Número de socio");
  await expect(number).toBeFocused();
  await page.keyboard.type("7");
  await page.keyboard.press("Enter");
  await expect(page.getByRole("checkbox", { name: /Cuota ordinaria/ })).toBeChecked();

  await tabTo(page, page.getByLabel("Efectivo recibido"));
  await page.keyboard.type("5,00");
  await page.keyboard.press("Enter");
  await tabTo(page, page.getByRole("dialog").getByRole("button", { name: /^Cobrar/ }));
  await page.keyboard.press("Enter");

  await expect(page.getByRole("region", { name: "Comprobante 001-000008" })).toBeVisible();
  await expect(page.getByRole("button", { name: "Siguiente socio" })).toBeFocused();
});

test("a teller pays a withdrawal with the code of the member", async ({ page }) => {
  await signIn(page, "Entrar");
  await page.getByRole("link", { name: "Ventanilla", exact: true }).click();
  // The home of the teller has the same field: wait for the window before typing.
  await expect(page.getByRole("heading", { level: 1, name: "Ventanilla" })).toBeVisible();
  await page.getByLabel("Número de socio").fill("7");
  await page.getByRole("button", { name: "Buscar" }).click();
  await page.getByRole("tab", { name: "Retiro" }).click();
  await page.getByLabel("Valor a entregar").fill("80");
  await page.getByLabel("Código de retiro de la app del socio").fill("481027");
  await page.getByRole("button", { name: "Revisar y entregar" }).click();
  await page
    .getByRole("dialog")
    .getByRole("button", { name: /^Entregar/ })
    .click();

  await expect(page.getByRole("region", { name: "Comprobante 001-000008" })).toBeVisible();
});

test("the board authorizes a reversal", async ({ page }) => {
  await signIn(page, "Soy de la junta");
  await page.getByRole("link", { name: "Reversos" }).first().click();
  await page.getByRole("button", { name: "Revisar" }).click();

  const dialog = page.getByRole("dialog", { name: "¿Autorizar el reverso?" });
  await dialog.getByRole("button", { name: "Autorizar reverso" }).click();

  await expect(dialog).toBeHidden();
});

test("a member generates a code and reads a receipt", async ({ page }) => {
  await signIn(page, "Soy socio");
  await page.getByRole("link", { name: "Retirar en ventanilla" }).click();
  await page.getByRole("button", { name: "Generar código de retiro" }).click();
  await expect(page.getByText("481 027")).toBeVisible();

  await page.getByRole("link", { name: "Comprobantes" }).click();

  await expect(page.getByRole("region", { name: "Comprobante 001-000008" })).toBeVisible();
  await expect(page.getByText("Verificado con la asociación")).toBeVisible();
});

const SCREENS = [
  ["Entrar", ["/teller", "/cash-window", "/operations", "/receipts"]],
  ["Soy de la junta", ["/board", "/operations", "/reversals"]],
  ["Soy socio", ["/member", "/withdraw", "/my-receipts"]],
] as const;

for (const width of [390, 1024, 1366]) {
  for (const [link, routes] of SCREENS) {
    test(`no screen of "${link}" scrolls sideways at ${width}px`, async ({ page }) => {
      await page.setViewportSize({ width, height: 800 });
      await signIn(page, link);
      for (const route of routes) {
        await page.goto(route);
        await expect(page.getByRole("heading", { level: 1 }).first()).toBeVisible();
        await expect(page.getByRole("status").and(page.locator("[aria-busy]"))).toHaveCount(0);
        const overflow = await page.evaluate(
          () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
        );
        expect(overflow, `${route} at ${width}px`).toBeLessThanOrEqual(0);
      }
    });
  }
}

test("on a phone the member sees the amount of each receipt", async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 800 });
  await signIn(page, "Soy socio");
  await page.goto("/my-receipts");

  const table = page.getByRole("table", { name: "Mis comprobantes" });

  await expect(table.getByRole("row").nth(1).getByRole("cell").last()).toBeInViewport({ ratio: 1 });
});

test("on a phone the board reads the reason of a reversal", async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 800 });
  await signIn(page, "Soy de la junta");
  await page.goto("/reversals");

  const reason = page.getByRole("table", { name: "Reversos" }).getByRole("cell").nth(2);
  await expect(reason).toBeVisible();

  expect((await reason.boundingBox())?.width).toBeGreaterThanOrEqual(180);
});

test("the withdraw button of the member home shows on the navy panel", async ({ page }) => {
  await signIn(page, "Soy socio");

  const button = page.getByRole("link", { name: "Retirar en ventanilla" });

  await expect(button).toHaveCSS("background-color", "rgba(0, 0, 0, 0)");
  await button.hover();
  await expect(button).toHaveCSS("background-image", /linear-gradient/);
});

test("a state of the till reads in black on white", async ({ page }) => {
  await signIn(page, "Entrar");
  await page.goto("/operations");

  const status = page.locator(".MuiChip-root", { hasText: /^Completada$/ }).first();

  await expect(status).toHaveCSS("background-color", "rgb(255, 255, 255)");
  await expect(status).toHaveCSS("color", "rgb(15, 23, 42)");
});

test("every role reads the operation in the color of the folio", async ({ page }) => {
  for (const [link, route, table] of [
    ["Soy socio", "/my-receipts", "Mis comprobantes"],
    ["Soy de la junta", "/operations", "Operaciones"],
    ["Entrar", "/operations", "Operaciones"],
  ] as const) {
    await page.context().clearCookies();
    await signIn(page, link);
    await page.goto(route);
    const row = page.getByRole("table", { name: table }).getByRole("row").nth(1);
    const folio = row.getByRole("cell", { name: /^\d{3}-\d+$/ });
    const operation = link === "Soy socio" ? row.getByRole("button") : row.getByRole("cell").nth(2);

    const color = await folio.evaluate((cell) => getComputedStyle(cell).color);

    await expect(operation).toHaveCSS("color", color);
  }
});
