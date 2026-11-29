import { test, expect, _electron as electron } from "@playwright/test";
import { join } from "node:path";

const APP_PATH = join(__dirname, "../../out/main/index.js");

test.describe("Desktop Authentication Flow", () => {
  let electronApp: Awaited<ReturnType<typeof electron.launch>>;
  let page: Awaited<ReturnType<typeof electronApp.firstWindow>>;

  test.beforeAll(async () => {
    electronApp = await electron.launch({
      args: [APP_PATH],
      env: {
        ...process.env,
        NODE_ENV: "development",
      },
    });
    page = await electronApp.firstWindow();
    await page.waitForLoadState("domcontentloaded");
  });

  test.afterAll(async () => {
    await electronApp.close();
  });

  test("should show sign-in page when not authenticated", async () => {
    await expect(page.locator("text=Iniciar sesión")).toBeVisible({ timeout: 10000 });
    await expect(page.locator("text=SolidariaPlus")).toBeVisible();
  });

  test("should initiate sign-in flow when clicking sign in", async () => {
    const signInButton = page.locator("button:has-text('Iniciar sesión')").first();
    await expect(signInButton).toBeVisible();

    const newPagePromise = electronApp.waitForEvent("window");
    await signInButton.click();

    const authWindow = await newPagePromise;
    await authWindow.waitForLoadState("domcontentloaded");

    await expect(authWindow.locator("text=Inicia sesión")).toBeVisible({ timeout: 15000 });
    await authWindow.close();
  });

  test("should handle sign-out correctly", async () => {
    await page.reload();
    await page.waitForLoadState("domcontentloaded");

    await expect(page.locator("text=Iniciar sesión")).toBeVisible({ timeout: 10000 });
  });

  test("should persist session after restart", async () => {
    await electronApp.close();

    electronApp = await electron.launch({
      args: [APP_PATH],
      env: {
        ...process.env,
        NODE_ENV: "development",
      },
    });
    page = await electronApp.firstWindow();
    await page.waitForLoadState("domcontentloaded");

    await expect(page.locator("text=Panel de control")).toBeVisible({ timeout: 10000 });
  });
});

test.describe("Session Management", () => {
  let electronApp: Awaited<ReturnType<typeof electron.launch>>;
  let page: Awaited<ReturnType<typeof electronApp.firstWindow>>;

  test.beforeAll(async () => {
    electronApp = await electron.launch({
      args: [join(__dirname, "../../out/main/index.js")],
      env: {
        ...process.env,
        NODE_ENV: "development",
      },
    });
    page = await electronApp.firstWindow();
    await page.waitForLoadState("domcontentloaded");
  });

  test.afterAll(async () => {
    await electronApp.close();
  });

  test("should show user menu with role", async () => {
    await page.locator("[aria-label='Cuenta de usuario']").click();
    await expect(page.locator("text=Directorio")).toBeVisible();
  });

  test("should sign out current session", async () => {
    await page.locator("[aria-label='Cuenta de usuario']").click();
    await page.locator("text=Cerrar esta sesión").click();
    await page.locator("button:has-text('Cerrar sesión')").click();

    await expect(page.locator("text=Iniciar sesión")).toBeVisible({ timeout: 10000 });
  });

  test("should sign out all sessions", async () => {
    await page.reload();
    await page.waitForLoadState("domcontentloaded");

    await page.locator("[aria-label='Cuenta de usuario']").click();
    await page.locator("text=Cerrar todas las sesiones").click();
    await page.locator("input[value='all']").check();
    await page.locator("button:has-text('Cerrar sesión')").click();

    await expect(page.locator("text=Iniciar sesión")).toBeVisible({ timeout: 10000 });
  });
});
