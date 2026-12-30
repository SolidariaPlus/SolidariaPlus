# @solidariaplus/mobile

Android app for members, built with Expo and React Native. Staff accounts get "access denied".

Five tabs: **Inicio** (available balance, withdrawal code, dues to pay, last receipt, latest movements), **Ahorros** (account
statement by period, movement detail), **Cuotas** (unpaid dues, arrears, due detail), **Recibos** (receipts
of the window, checked against the association) and **Perfil** (membership, certificate, sign-out).
Money moves only at the teller window: for a withdrawal the member shows a 6-digit code that lasts
2 minutes and is never stored. Amounts can be hidden. From 600 dp wide the tabs become a side rail.

- **Auth:** OAuth 2.0 Authorization Code + PKCE against MS-17, in a browser tab.
  Client `solidaria-mobile`, redirect `ec.solidariaplus.mobile:/oauth2/callback`.
- **Tokens:** refresh token in `expo-secure-store`, access token in memory.
- **Package:** `com.solidariaplus.mobile` (`arm64-v8a`). Expo Go is not supported (custom scheme).

## Structure

```text
apps/mobile/
├── app.json          # Expo config: package, scheme, icons, plugins
├── assets/           # logo and launcher icons
├── plugins/          # native theme: light only, brand colour
├── scripts/          # APK build and signing key
└── src/
    ├── auth/         # session, PKCE, secure storage
    ├── config/       # runtime configuration
    ├── dues/         # dues and arrears (MS-04)
    ├── member/       # membership data and certificate
    ├── savings/      # balance, statement and movement detail (MS-03)
    ├── screens/      # app screens and tabs
    ├── shared/       # data loading
    ├── teller/       # receipts and withdrawal code (MS-08)
    ├── test/         # test fakes
    └── ui/           # shared components and theme
```

Shared packages: `@solidariaplus/auth`, `@solidariaplus/member-api`, `@solidariaplus/savings-api`,
`@solidariaplus/contributions-api`, `@solidariaplus/teller-api`.

## Requirements

Node and pnpm (`.tool-versions`), JDK 17, Android SDK, and a phone with USB debugging
(Xiaomi: also "Install via USB").

Run all commands in PowerShell, from the repository root:

```powershell
pnpm install
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
$env:Path+=";$env:ANDROID_HOME\platform-tools"
adb devices
```

## Development (local backend)

Start the backend and the web client first ([`apps/web/README.md`](../web/README.md)). The savings
screens also need `core-savings-service` (8083) and the dues screens
`interest-and-contributions-service` (8084). Receipts and withdrawal codes need
`teller-transactions-service` (8088). All are reached through the same Vite proxy.

`adb reverse` connects over IPv4, so start the web client with:

```powershell
pnpm --filter @solidariaplus/web dev --host 127.0.0.1
```

```powershell
adb reverse tcp:5173 tcp:5173   # web, auth, APIs (Vite proxy)
adb reverse tcp:4566 tcp:4566   # LocalStack (certificates)
adb reverse tcp:8082 tcp:8082   # Metro (8081 is used by MS-01)

pnpm turbo run build --filter=@solidariaplus/mobile^...
cd apps\mobile
pnpm exec expo run:android --port 8082          # first run or native changes
pnpm exec expo start --dev-client --port 8082   # afterwards
```

- Run `adb reverse` again after unplugging the phone.
- Default URL is `http://localhost:5173`. To override it, copy `.env.example` to `.env.local` and set
  `EXPO_PUBLIC_ISSUER` and `EXPO_PUBLIC_API_ENDPOINT`.
- A `.env.local` that points to QA also applies here. To use the local backend without editing it,
  set both variables in the shell and add `--clear`:

  ```powershell
  $env:EXPO_PUBLIC_ISSUER="http://localhost:5173/auth"
  $env:EXPO_PUBLIC_API_ENDPOINT="http://localhost:5173/api"
  pnpm exec expo start --dev-client --port 8082 --clear
  ```

- Test account: a teller registers the candidate, the board admits them, a teller issues the
  activation code. In the app: "Iniciar sesión" → "Activa tu cuenta con el código de ventanilla".

## Release APK

A release APK is standalone (no Metro) and has its URLs compiled in.

### Signing key (once)

```powershell
pnpm --filter @solidariaplus/mobile apk:key
```

Stored in `%USERPROFILE%\.solidariaplus\`. **Back it up and never commit it:** without it, installed
apps cannot be updated.

### QA

No URL is committed: it belongs to the AWS account. The pipeline passes the `PUBLIC_ORIGIN` variable
of the `qa` GitHub environment (set it with `gh variable set PUBLIC_ORIGIN --env qa --body <invoke URL>`;
the value is the SSM parameter `/solidaria/qa/a1/platform/http-api-endpoint`). A local build sets it too.

```powershell
$env:SOLIDARIA_PUBLIC_ORIGIN="https://<qa-api-host>"
$env:SOLIDARIA_VERSION="1.0.0"   # default: 0.0.0
pnpm --filter @solidariaplus/mobile apk:qa
adb install -r apps\mobile\dist\solidariaplus-qa-v1.0.0.apk
```

### Production

```powershell
$env:SOLIDARIA_PUBLIC_ORIGIN="https://<production-api-host>"
$env:SOLIDARIA_VERSION="1.0.0"
pnpm --filter @solidariaplus/mobile apk:prod
adb install -r apps\mobile\dist\solidariaplus-prod-v1.0.0.apk
```

### Notes

- All builds share one package name. To switch between a development and a release build, run
  `adb uninstall com.solidariaplus.mobile` first (different signature).
- Android rejects installing a lower version over a higher one.
- On Windows the script builds in `C:\spb` (`SOLIDARIA_BUILD_DIR`) and needs ninja ≥ 1.12
  (bundled with CLion, or set `SOLIDARIA_NINJA`).

## Tests and checks

```powershell
pnpm turbo run lint typecheck test --filter=@solidariaplus/mobile   # all
pnpm --filter @solidariaplus/mobile test                            # Jest only (after a build)
```

## Dues in QA and production

The dues screens call `/api/savings/interest-and-contributions/graphql`, so they need
`interest-and-contributions-service` deployed and `/api/savings` routed in that environment.

## CI/CD

| Environment | Trigger                                                         | Workflow           | API URL                   |
| ----------- | --------------------------------------------------------------- | ------------------ | ------------------------- |
| QA          | push to `qa` touching `apps/mobile`, `packages` or the lockfile | `deploy-qa.yml`    | QA HTTP API (SSM)         |
| Production  | merge of `qa` into `main`                                       | `promote-prod.yml` | Production HTTP API (SSM) |

**Secrets**, required in the GitHub environments `qa` and `production`:

```powershell
$env_name="qa"   # or "production"
$dir="$env:USERPROFILE\.solidariaplus"
$password=((Get-Content "$dir\signing.properties") -match '^password=') -replace '^password=',''
gh secret set MOBILE_KEYSTORE_PASSWORD --env $env_name --body "$password"
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$dir\mobile-release.keystore")) | gh secret set MOBILE_KEYSTORE_BASE64 --env $env_name
```

**Versioning:** semantic, from Conventional Commits (`.github/scripts/version.sh`). First release
`1.0.0`; `fix` → patch, `feat` → minor, breaking change → major. Git tag: `mobile-v<version>`.
`versionCode` = major × 10000 + minor × 100 + patch. Production builds the tag released in QA.

### Savings in production

Not available yet. Before a production APK can show balances:

1. Enable slot `A2` of `prod` in `infra/accounts.yml` and apply its infrastructure.
2. Forward `/api/savings` from the A1 gateway (`infra/terraform/envs/prod/a1/terraform.tfvars`).
3. Release `core-savings-service` and this app to `main` (`tools/slice`).

## APK storage (AWS S3)

Private buckets, written by the pipeline (`.github/scripts/releases-bucket.sh`):

| Environment | Bucket                                           | Objects                                                                              |
| ----------- | ------------------------------------------------ | ------------------------------------------------------------------------------------ |
| QA          | `solidaria-qa-a1-mobile-releases-<account-id>`   | `mobile/solidariaplus-qa-v<version>.apk`<br>`mobile/solidariaplus-qa-latest.apk`     |
| Production  | `solidaria-prod-a1-mobile-releases-<account-id>` | `mobile/solidariaplus-prod-v<version>.apk`<br>`mobile/solidariaplus-prod-latest.apk` |

Download the latest QA APK (needs current AWS Academy credentials):

```powershell
$account = aws sts get-caller-identity --profile solidaria-qa-a1 --query Account --output text
$bucket = "solidaria-qa-a1-mobile-releases-$account"
aws s3 ls "s3://$bucket/mobile/" --profile solidaria-qa-a1
aws s3 cp "s3://$bucket/mobile/solidariaplus-qa-latest.apk" . --profile solidaria-qa-a1
```

## Troubleshooting

**Windows "path too long" in the development build** (`CreateProcess error=2`, `ninja: error`).
Build the native app once from a short copy; repeat only if native dependencies or `app.json` change.

1. Copy the repository without `node_modules` to a short folder, e.g. `C:\spb`.
2. In the copy, add `nodeLinker: hoisted` to `pnpm-workspace.yaml`, then run
   `pnpm install --frozen-lockfile --ignore-scripts` and
   `pnpm turbo run build --filter=@solidariaplus/mobile^...`.
3. In the copy's `apps\mobile`: `node ..\..\node_modules\expo\bin\cli prebuild --platform android`.
4. Enable Windows long paths and append to `android\app\build.gradle` (ninja ≥ 1.12):
   ```groovy
   android.defaultConfig.externalNativeBuild.cmake.arguments "-DCMAKE_MAKE_PROGRAM=C:/path/to/ninja.exe"
   ```
5. In the copy's `apps\mobile`: `node ..\..\node_modules\expo\bin\cli run:android --no-bundler`.
6. In the real repository: `pnpm exec expo start --dev-client --port 8082`.

**Sign-out:** the browser tab stays open until closed, because `solidaria-mobile` has no post-logout
redirect.
