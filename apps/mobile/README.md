# @solidariaplus/mobile

Android client for members (Expo, React Native). Staff accounts get an "access denied" screen; they
use the web and desktop clients.

Sign-in, activation and the second factor are the pages of MS-17, opened in a browser tab with
Authorization Code + PKCE (client `solidaria-mobile`). The refresh token is stored with
`expo-secure-store`; the access token lives in memory.

Expo Go cannot be used: the redirect URI `ec.solidariaplus.mobile:/oauth2/callback` needs the custom
scheme of a development build.

## Run on a phone against the local backend

1. Enable USB debugging on the phone and check that `adb devices` lists it. On Xiaomi phones also
   enable "Install via USB".
2. Start the backend and the web client as described in [`apps/web/README.md`](../web/README.md). The
   app reaches the services through the Vite proxy on port 5173.
3. From the repository root, in PowerShell:

```powershell
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
$env:Path+=";$env:ANDROID_HOME\platform-tools"
adb reverse tcp:5173 tcp:5173   # web, auth and APIs
adb reverse tcp:4566 tcp:4566   # certificate downloads (LocalStack)
adb reverse tcp:8082 tcp:8082   # Metro (8081 belongs to MS-01)

pnpm turbo run build --filter=@solidariaplus/mobile^...
cd apps\mobile
pnpm exec expo run:android --port 8082   # first time, or after changing native dependencies
pnpm exec expo start --dev-client --port 8082   # afterwards
```

`adb reverse` is lost when the cable is unplugged: run it again.

To get a member account: a teller registers the candidate in the web, the board admits it, and a
teller issues the activation code. On the phone tap "Iniciar sesión" and then "Activa tu cuenta con
el código de ventanilla".

## Standalone APK per environment

A release APK carries its JavaScript, so it runs without Metro or a cable. Each environment is one
file in `environments/` with its `issuer` and `apiEndpoint` (public HTTPS URLs, not secrets). All
builds are the same app (`com.solidariaplus.mobile`): installing one replaces the other.

```powershell
pnpm --filter @solidariaplus/mobile apk:key   # once: creates the signing key
pnpm --filter @solidariaplus/mobile apk:qa    # dist\solidariaplus-qa-<version>.apk
adb install -r apps\mobile\dist\solidariaplus-qa-0.0.0.apk
```

- The key and its password are in `%USERPROFILE%\.solidariaplus\`. Back that folder up: without it an
  installed app cannot be updated. Never copy it into the repository, which is public.
- A phone holding the development build must uninstall it first, because the signature differs
  (`adb uninstall com.solidariaplus.mobile`).
- On Windows the script builds in `C:\spb` (`SOLIDARIA_BUILD_DIR`) and needs ninja 1.12 or later,
  taken from CLion or from `SOLIDARIA_NINJA`.
- The URL is compiled into the APK: if the environment gets a new one, edit its file and build again.

### Built by the pipeline

A push to `qa` that touches `apps/mobile`, `packages` or the lockfile runs the `mobile-*` jobs of
`deploy-qa.yml`. They build the APK with the current URL of the QA HTTP API and store it in the private
bucket `solidaria-qa-a1-mobile-releases-<account>` (Terraform `envs/qa/a1`):

- `mobile/solidariaplus-qa-latest.apk`
- `mobile/solidariaplus-qa-v<version>.apk`

Download it with the credentials of the QA account:

```powershell
$account = aws sts get-caller-identity --profile solidaria-qa-a1 --query Account --output text
aws s3 cp "s3://solidaria-qa-a1-mobile-releases-$account/mobile/solidariaplus-qa-latest.apk" . --profile solidaria-qa-a1
```

The jobs need two secrets in the GitHub environment `qa`, set once from the local signing key:

```powershell
$dir = "$env:USERPROFILE\.solidariaplus"
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$dir\mobile-release.keystore")) | gh secret set MOBILE_KEYSTORE_BASE64 --env qa
((Get-Content "$dir\signing.properties") -match '^password=') -replace '^password=', '' | gh secret set MOBILE_KEYSTORE_PASSWORD --env qa
```

### Versions and Production

The version is semantic and comes from the Conventional Commits that touch `apps/mobile`, `packages` or
the lockfile (`.github/scripts/version.sh`): the first release is `1.0.0`, `fix` raises the patch, `feat`
the minor and a breaking change the major. It is recorded as the git tag `mobile-v<version>` and is also
the Android `versionName` (`versionCode` = major·10000 + minor·100 + patch).

A merge of `qa` into `main` runs `promote-prod.yml`, which builds the Production APK from the tag of the
version released in QA, with the URL of the Production HTTP API, and stores it in
`solidaria-prod-a1-mobile-releases-<account>`. It needs the GitHub environment `production` with the same
two secrets. To build one locally, set `SOLIDARIA_PUBLIC_ORIGIN` and run `pnpm apk:prod`.

## Windows: "path too long" in the development build

The native build fails when the repository lives in a deep folder (`CreateProcess error=2` or
`ninja: error: ... No such file or directory`). The development APK holds only native code, so it can
be built once from a short throwaway copy while Metro keeps serving the JavaScript from the real
repository. Repeat this only when a native dependency or `app.json` changes.

1. Copy the repository, without `node_modules`, to a short folder such as `C:\spb`.
2. In the copy only, add `nodeLinker: hoisted` to `pnpm-workspace.yaml` and run
   `pnpm install --frozen-lockfile --ignore-scripts`.
3. In the copy, run `node ..\..\node_modules\expo\bin\cli prebuild --platform android` from
   `apps\mobile`.
4. The `ninja` of the Android SDK (CMake 3.22.1) cannot create paths over 260 characters. Append to
   the copy's `android\app\build.gradle`, pointing to ninja 1.12 or later (CLion bundles one), with
   Windows long paths enabled:

```groovy
android.defaultConfig.externalNativeBuild.cmake.arguments "-DCMAKE_MAKE_PROGRAM=C:/path/to/ninja.exe"
```

5. From the copy's `apps\mobile`, run `node ..\..\node_modules\expo\bin\cli run:android --no-bundler`.
6. Back in the real repository, run `pnpm exec expo start --dev-client --port 8082`.

## Configuration

A development build uses `http://localhost:5173` by default. For another environment copy
`.env.example` to `.env.local` and set `EXPO_PUBLIC_ISSUER` and `EXPO_PUBLIC_API_ENDPOINT`. Release
builds have no default and refuse to start without them.

## Checks

```powershell
pnpm turbo run lint typecheck test --filter=@solidariaplus/mobile
```

## Known limitation

Signing out revokes the tokens and then opens MS-17 `/connect/logout` to end the browser session.
`solidaria-mobile` has no post-logout redirect, so the tab stays open until the user closes it.
