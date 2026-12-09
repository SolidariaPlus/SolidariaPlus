// Windows only: one NSIS installer per environment. See scripts/dist.mjs.
// CommonJS because electron-builder 24 cannot load an ES module configuration.
const { join } = require("node:path");
const { resolveEnvironment } = require("./scripts/environment.mjs");

const environment = resolveEnvironment();
const version = process.env["SOLIDARIA_VERSION"] || "0.0.0";

module.exports = {
  appId: environment.appId,
  productName: environment.productName,
  copyright: "SolidariaPlus",
  directories: { output: "dist", buildResources: "build-resources" },
  // Everything is bundled into out/, so no node_modules travel in the installer.
  files: ["out/**/*", "package.json"],
  // A name per environment keeps install folders and user data apart.
  extraMetadata: {
    name: `solidariaplus-desktop-${environment.name}`,
    productName: environment.productName,
    version,
  },
  artifactName: `solidariaplus-${environment.name}-v${version}.\${ext}`,
  win: {
    target: [{ target: "nsis", arch: ["x64"] }],
    icon: "build-resources/icon.ico",
    // Stamping icon and version into the .exe extracts a tool archive with symlinks, which Windows
    // refuses without Developer Mode. CI runners can; set CI=true to do the same locally.
    signAndEditExecutable: process.env["CI"] === "true",
  },
  // Replaces the Electron icon of the .exe, which the shortcuts and the taskbar show. Needed because
  // signAndEditExecutable is off outside CI; rcedit works without Developer Mode.
  afterPack: async ({ appOutDir, packager }) => {
    const { rcedit } = await import("rcedit");
    await rcedit(join(appOutDir, `${packager.appInfo.productFilename}.exe`), {
      icon: join(__dirname, "build-resources/icon.ico"),
    });
  },
  nsis: {
    oneClick: false,
    allowToChangeInstallationDirectory: true,
    createDesktopShortcut: true,
    createStartMenuShortcut: true,
    shortcutName: environment.productName,
  },
  publish: null,
};
