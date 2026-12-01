import {
  test,
  expect,
  _electron as electron,
  type ElectronApplication,
  type Page,
} from "@playwright/test";
import { mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";

// Covers what runs without an identity provider; flows behind a real session need a live MS-17.
const APP_PATH = join(__dirname, "../../out/main/index.js");

type RecordingGlobal = typeof globalThis & { openedUrls: string[] };

test.describe("Desktop sign-in without a session", () => {
  let userData: string;
  let electronApp: ElectronApplication;
  let page: Page;

  test.beforeAll(async () => {
    userData = mkdtempSync(join(tmpdir(), "solidaria-e2e-"));
    electronApp = await electron.launch({ args: [APP_PATH, `--user-data-dir=${userData}`] });
    // Record the system-browser hand-off instead of opening it.
    await electronApp.evaluate(({ shell }) => {
      const recording = globalThis as RecordingGlobal;
      recording.openedUrls = [];
      shell.openExternal = async (url) => {
        recording.openedUrls.push(url);
      };
    });
    page = await electronApp.firstWindow();
  });

  test.afterAll(async () => {
    await electronApp?.close();
    rmSync(userData, { recursive: true, force: true });
  });

  test("redirects an anonymous user to the system browser with PKCE", async () => {
    await expect(page.getByText("Te llevamos al inicio de sesión seguro")).toBeVisible();

    const openedUrls = () => electronApp.evaluate(() => (globalThis as RecordingGlobal).openedUrls);
    await expect.poll(openedUrls).toHaveLength(1);

    const [opened] = await openedUrls();
    const url = new URL(opened!);
    expect(url.pathname).toMatch(/\/oauth2\/authorize$/);
    expect(url.searchParams.get("client_id")).toBe("solidaria-desktop");
    expect(url.searchParams.get("code_challenge_method")).toBe("S256");
    expect(url.searchParams.get("redirect_uri")).toMatch(/^http:\/\/127\.0\.0\.1:\d+\/callback$/);
  });

  test("exposes only the preload bridge to the renderer", async () => {
    const globals = await page.evaluate(() => ({
      bridge: Object.keys((window as unknown as { solidaria: object }).solidaria).sort(),
      node: typeof (window as unknown as { require?: unknown }).require,
    }));
    expect(globals).toEqual({ bridge: ["app", "auth", "platform", "window"], node: "undefined" });
  });

  test("shows the signed-out page without reopening the browser", async () => {
    await page.evaluate(() => {
      window.location.hash = "#/session-ended";
    });
    await expect(page.getByRole("button", { name: "Iniciar sesión de nuevo" })).toBeVisible();
  });
});
