import { expect, test } from "@playwright/test";

// The fake gateway signs in a teller; against a deployed environment these tests need real
// credentials, so they run only on the local stack.
const local = !process.env["BASE_URL"];

test("an anonymous visitor is sent to the identity service", async ({ page }) => {
  await page.goto("/");
  await expect(page).toHaveURL(/\/auth\/(oauth2\/authorize|login)/);
});

test("the client publishes the OpenID configuration of the same origin", async ({ request }) => {
  const response = await request.get("/runtime-config.json");
  expect(response.ok()).toBe(true);
  const config = (await response.json()) as { issuer: string; clientId: string };
  expect(config.issuer).toMatch(/\/auth$/);
  expect(config.clientId).toBe("solidaria-web");
});

test.describe("local stack", () => {
  test.skip(!local, "needs the fake gateway");

  test("signs in, shows the start page and signs out", async ({ page }) => {
    await page.goto("/");
    await page.getByRole("link", { name: "Entrar" }).click();
    await expect(page.getByRole("heading", { name: "Panel de ventanilla" })).toBeVisible();

    await page.getByRole("button", { name: "Cerrar sesión" }).first().click();
    await page.getByRole("button", { name: "Cerrar sesión" }).last().click();
    await expect(page).toHaveURL(/signed-out/);
  });
});
