import { expect, test, type Page } from "@playwright/test";

test.skip(!!process.env["BASE_URL"], "needs the fake gateway or credentials of each role");

async function signIn(page: Page, link: string) {
  await page.goto("/");
  await page.getByRole("link", { name: link, exact: true }).click();
}

test("a member reads their balance and statement, and goes back without a blank screen", async ({
  page,
}) => {
  await signIn(page, "Soy socio");
  const balance = page.getByRole("region", { name: "Saldo de la cuenta" });
  await expect(balance).toContainText("950,50");

  await page.getByRole("link", { name: "Ver estado de cuenta" }).click();
  await expect(page.getByRole("table", { name: "Movimientos" })).toContainText("Saldo inicial");

  await page.goBack();
  await expect(page).toHaveURL(/\/member$/);
  await expect(balance).toBeVisible();
});

test("a teller opens the account of a member from their number", async ({ page }) => {
  await signIn(page, "Entrar");
  await page.getByLabel("Número de socio").fill("7");
  await page.getByRole("button", { name: "Ver cuenta" }).click();

  await expect(page).toHaveURL(/\/members\/.+\/savings$/);
  await expect(page.getByRole("region", { name: "Saldo de la cuenta" })).toBeVisible();
  await expect(page.getByRole("button", { name: "Reconstruir saldo" })).toHaveCount(0);
});

test("the board rebuilds the balance of an account", async ({ page }) => {
  await signIn(page, "Soy de la junta");
  await page.getByRole("link", { name: "Cuentas de ahorros" }).click();
  await expect(page.getByRole("heading", { level: 1, name: "Cuentas de ahorros" })).toBeVisible();
  await page.getByLabel("Número de socio").fill("7");
  await page.getByRole("button", { name: "Ver cuenta" }).click();
  await page.getByRole("button", { name: "Reconstruir saldo" }).click();

  await expect(page.getByText("El saldo reconstruido coincide")).toBeVisible();
});
