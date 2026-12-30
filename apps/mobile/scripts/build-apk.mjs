// Builds a signed, standalone APK for one environment: node scripts/build-apk.mjs qa
// `local` builds the development app instead: debug signed, its JavaScript comes from Metro.
import { execFileSync, execSync } from "node:child_process";
import {
  appendFileSync,
  copyFileSync,
  existsSync,
  mkdirSync,
  readdirSync,
  readFileSync,
  rmSync,
  statSync,
  writeFileSync,
} from "node:fs";
import { createRequire } from "node:module";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { signingEnvironment } from "./signing.mjs";

const mobileDir = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const repoDir = resolve(mobileDir, "../..");
const windows = process.platform === "win32";
// Native builds exceed the Windows path limit in a deep folder, so they run in a short copy.
const buildRoot = windows ? resolve(process.env.SOLIDARIA_BUILD_DIR ?? "C:/spb") : repoDir;
const buildMobile = join(buildRoot, "apps/mobile");
const MARKER = ".solidaria-build-copy";
// Workspace packages of the app, from its manifest. Sorted, so auth is built before its users.
const SHARED = Object.keys(
  JSON.parse(readFileSync(join(mobileDir, "package.json"), "utf8")).dependencies,
)
  .filter((name) => name.startsWith("@solidariaplus/"))
  .map((name) => name.split("/")[1])
  .sort();

const environmentName = process.argv[2];
// No URL is committed: the pipeline passes the PUBLIC_ORIGIN variable of its GitHub environment.
const origin = process.env.SOLIDARIA_PUBLIC_ORIGIN?.replace(/\/+$/, "");
if (!environmentName) throw new Error("Usage: build-apk.mjs <environment>");
const local = environmentName === "local";
if (!local && !origin?.startsWith("https://")) {
  throw new Error(`The ${environmentName} build needs SOLIDARIA_PUBLIC_ORIGIN, an https URL`);
}
const environment = local ? undefined : { issuer: `${origin}/auth`, apiEndpoint: `${origin}/api` };
const signing = local ? {} : signingEnvironment();

// The pipeline passes the released version; a local build uses the one of app.json.
const version =
  process.env.SOLIDARIA_VERSION ??
  JSON.parse(readFileSync(join(mobileDir, "app.json"), "utf8")).expo.version;
const [, major, minor, patch] = /^(\d+)\.(\d{1,2})\.(\d{1,2})$/.exec(version) ?? [];
if (patch === undefined)
  throw new Error(`Version must be <major>.<minor 0-99>.<patch 0-99>: ${version}`);
// Android only installs an update whose code is higher.
const versionCode = Math.max(1, Number(major) * 10000 + Number(minor) * 100 + Number(patch));

// Settings that pnpm exports to scripts would point the nested commands back to the real workspace.
const childEnv = {
  ...Object.fromEntries(Object.entries(process.env).filter(([key]) => !/^(npm_|pnpm_)/i.test(key))),
  ...signing,
  CI: "true",
  NODE_ENV: local ? "development" : "production",
  // The development app reads its URLs from Metro, so none is compiled in.
  ...(environment && {
    EXPO_PUBLIC_ISSUER: environment.issuer,
    EXPO_PUBLIC_API_ENDPOINT: environment.apiEndpoint,
  }),
  ANDROID_HOME: process.env.ANDROID_HOME ?? join(process.env.LOCALAPPDATA ?? "", "Android", "Sdk"),
};

const run = (file, args, cwd) => execFileSync(file, args, { cwd, env: childEnv, stdio: "inherit" });
const node = (cwd, args) => run(process.execPath, args, cwd);

function remove(path) {
  rmSync(path, { recursive: true, force: true, maxRetries: 5, retryDelay: 1000 });
}

function copyRepository() {
  if (existsSync(buildRoot) && readdirSync(buildRoot).length > 0) {
    if (!existsSync(join(buildRoot, MARKER))) {
      throw new Error(`${buildRoot} exists and is not a build copy; set SOLIDARIA_BUILD_DIR`);
    }
    // Drop sources that may have been deleted or renamed since the last build.
    for (const path of ["apps/mobile/src", "apps/mobile/environments", "apps/mobile/scripts"]) {
      remove(join(buildRoot, path));
    }
    for (const name of SHARED) {
      remove(join(buildRoot, "packages", name, "src"));
      remove(join(buildRoot, "packages", name, "dist"));
    }
  }
  mkdirSync(buildRoot, { recursive: true });
  writeFileSync(join(buildRoot, MARKER), "Disposable copy made by apps/mobile/scripts.\n");
  const files = execSync("git ls-files -co --exclude-standard -z", {
    cwd: repoDir,
    maxBuffer: 64 * 1024 * 1024,
  })
    .toString()
    .split("\0");
  for (const file of files) {
    const source = join(repoDir, file);
    if (!file || !existsSync(source) || !statSync(source).isFile()) continue;
    const target = join(buildRoot, file);
    mkdirSync(dirname(target), { recursive: true });
    copyFileSync(source, target);
  }
  // A flat node_modules keeps native paths short; only the copy uses it.
  appendFileSync(join(buildRoot, "pnpm-workspace.yaml"), "\nnodeLinker: hoisted\n");
  execSync("pnpm install --frozen-lockfile --ignore-scripts", {
    cwd: buildRoot,
    env: { ...childEnv, NODE_ENV: "development" },
    stdio: "inherit",
  });
}

function buildSharedPackages() {
  const require = createRequire(join(buildRoot, "package.json"));
  const tsc = join(dirname(require.resolve("typescript/package.json")), "bin/tsc");
  for (const name of SHARED) {
    const directory = join(buildRoot, "packages", name);
    // Packages without a build, such as ui, are consumed as sources.
    if (existsSync(join(directory, "tsconfig.build.json"))) {
      node(directory, [tsc, "-p", "tsconfig.build.json"]);
    }
  }
}

/** The ninja of CMake 3.22.1 cannot create paths over 260 characters. */
function findNinja() {
  if (process.env.SOLIDARIA_NINJA) return process.env.SOLIDARIA_NINJA;
  const packages = join(process.env.LOCALAPPDATA ?? "", "Microsoft/WinGet/Packages");
  const winget = existsSync(packages)
    ? readdirSync(packages)
        .filter((name) => name.startsWith("Ninja-build.Ninja"))
        .map((name) => join(packages, name, "ninja.exe"))
    : [];
  const jetbrains = "C:/Program Files/JetBrains";
  const clion = existsSync(jetbrains)
    ? readdirSync(jetbrains)
        .filter((name) => name.startsWith("CLion"))
        .map((name) => join(jetbrains, name, "bin/ninja/win/x64/ninja.exe"))
    : [];
  return [...winget, ...clion].find((path) => existsSync(path));
}

function configureGradle() {
  const release = [
    "android {",
    "    signingConfigs {",
    "        solidaria {",
    '            storeFile file(System.getenv("SOLIDARIA_KEYSTORE"))',
    '            storePassword System.getenv("SOLIDARIA_KEYSTORE_PASSWORD")',
    '            keyAlias System.getenv("SOLIDARIA_KEY_ALIAS")',
    '            keyPassword System.getenv("SOLIDARIA_KEYSTORE_PASSWORD")',
    "        }",
    "    }",
    "    buildTypes { release { signingConfig signingConfigs.solidaria } }",
    `    defaultConfig { versionCode ${versionCode}; versionName "${version}" }`,
    "}",
    // A cached transform could keep the URLs of the previous environment.
    'react { extraPackagerArgs = ["--reset-cache"] }',
  ];
  const lines = ["", "// Added by apps/mobile/scripts/build-apk.mjs.", ...(local ? [] : release)];
  const ninja = windows ? findNinja() : undefined;
  if (ninja) {
    lines.push(
      `android.defaultConfig.externalNativeBuild.cmake.arguments "-DCMAKE_MAKE_PROGRAM=${ninja.replaceAll("\\", "/")}"`,
    );
  }
  appendFileSync(join(buildMobile, "android/app/build.gradle"), `${lines.join("\n")}\n`);
}

/** Fails the build when the bundle does not point at the requested environment. */
function checkBundle() {
  const directory = join(buildMobile, "android/app/build/generated/assets");
  const bundle = readdirSync(directory, { recursive: true }).find((path) =>
    path.endsWith("index.android.bundle"),
  );
  if (!bundle || !readFileSync(join(directory, bundle)).includes(environment.issuer)) {
    throw new Error(`The bundle does not contain ${environment.issuer}`);
  }
}

// Fails now rather than minutes into the native build.
if (windows && !findNinja()) {
  throw new Error(
    "ninja 1.12 or newer is needed: winget install Ninja-build.Ninja, or set SOLIDARIA_NINJA",
  );
}
if (windows) copyRepository();
buildSharedPackages();

const android = join(buildMobile, "android");
// The folder is only the working directory, never part of a command line that a shell parses.
function gradle(args, stdio = "inherit") {
  const options = { cwd: android, env: childEnv, stdio };
  // A .bat needs cmd.exe; the explicit .\ works where the current directory is not searched.
  if (windows) execFileSync("cmd.exe", ["/d", "/c", ".\\gradlew.bat", ...args], options);
  else execFileSync("./gradlew", args, options);
}
if (existsSync(android)) {
  try {
    // A daemon left by an earlier build can hold files that are about to be deleted.
    gradle(["--stop"], "ignore");
  } catch {
    // Nothing to stop.
  }
}
remove(android);
const expo = createRequire(join(buildMobile, "package.json")).resolve("expo/bin/cli");
node(buildMobile, [expo, "prebuild", "--platform", "android", "--no-install"]);
configureGradle();
const variant = local ? "debug" : "release";
gradle([local ? "app:assembleDebug" : "app:assembleRelease", "--no-daemon"]);
if (!local) checkBundle();

const name = local ? "local" : `${environmentName}-v${version}`;
const output = join(mobileDir, "dist", `solidariaplus-${name}.apk`);
mkdirSync(dirname(output), { recursive: true });
copyFileSync(join(android, `app/build/outputs/apk/${variant}/app-${variant}.apk`), output);
console.log(`\nAPK ready: ${output}`);
