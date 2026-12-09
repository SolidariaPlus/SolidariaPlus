import { expect, test } from "@playwright/test";

test.skip(!!process.env["BASE_URL"], "needs the fake gateway or credentials of a teller");

test("a teller lists the members", async ({ page }) => {
  await page.goto("/");
  await page.getByRole("link", { name: "Entrar" }).click();
  await page.getByRole("link", { name: "Ver socios" }).click();

  await expect(page).toHaveURL(/\/members$/);
  await expect(page.getByRole("table", { name: "Socios" })).toContainText("000007");
});

test("a protected page without a session goes to sign in", async ({ page }) => {
  await page.goto("/members");
  await expect(page).toHaveURL(/\/auth\/(oauth2\/authorize|login)/);
});
