import { expect, test, type Page } from "@playwright/test";

test.skip(!!process.env["BASE_URL"], "needs the fake gateway or credentials of each role");

async function signIn(page: Page, link: string) {
  await page.goto("/");
  await page.getByRole("link", { name: link, exact: true }).click();
}

test("a member sees what they owe", async ({ page }) => {
  await signIn(page, "Soy socio");
  await page.getByRole("link", { name: "Ver mis cuotas" }).click();

  await expect(page.getByRole("table", { name: "Cuotas pendientes" })).toContainText("5,00");
});

test("the board reviews a rate before setting it", async ({ page }) => {
  await signIn(page, "Soy de la junta");
  await page.getByRole("link", { name: "Tasas de interés" }).click();
  await expect(page.getByRole("table", { name: "Historial de tasas" })).toContainText("3,65 %");

  await page.getByLabel("Tasa anual (%)").fill("4");
  await page.getByRole("button", { name: "Revisar tasa" }).click();

  await expect(page.getByRole("dialog")).toContainText("4 % anual");
});

test("an accountant reconciles the interest of a month", async ({ page }) => {
  await signIn(page, "Soy de contabilidad");
  await page.getByRole("link", { name: "Conciliación" }).click();

  await expect(page.getByText("Cuadra", { exact: true })).toBeVisible();
});
