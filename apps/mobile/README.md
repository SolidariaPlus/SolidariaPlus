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
(Xiaomi: also "Install via USB"). On Windows also ninja 1.12 or newer:
`winget install Ninja-build.Ninja`.

## Run on your phone (local backend)

Windows, PowerShell. Every block starts at the repository root and each step needs the previous one.
Docker Desktop must be running and the phone connected with USB debugging.

### 1. Build and install the app

Needed the first time and after a change of native dependencies or `app.json`. Do it **before** starting
the backend: the build stops the running Gradle daemons.

```powershell
pnpm install
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
$env:Path+=";$env:ANDROID_HOME\platform-tools"
adb devices                                            # the phone must be listed as "device"
pnpm --filter @solidariaplus/mobile apk:local          # 10 to 20 minutes the first time
adb install -r apps\mobile\dist\solidariaplus-local.apk
```

`INSTALL_FAILED_UPDATE_INCOMPATIBLE` means a release build is installed: run
`adb uninstall com.solidariaplus.mobile` and install again.

### 2. Stores, brokers and libraries

The first start takes about 5 minutes. Name the services: the whole `identity` profile also starts
Prometheus on port 9090, the gRPC port of MS-03.

```powershell
docker compose --profile identity up -d --wait postgres postgres-provisioner valkey kafka kafka-provisioner rabbitmq rabbitmq-provisioner localstack
pnpm turbo run build --filter=@solidariaplus/auth-portal... --filter=@solidariaplus/web^... --filter=@solidariaplus/mobile^...
```

### 3. Microservices

One terminal each. Start MS-17 and wait until it answers, because the others validate its tokens.

```powershell
$env:SPRING_PROFILES_ACTIVE="local"; .\gradlew.bat :identity-access-service:bootRun             # MS-17, 8097
$env:SPRING_PROFILES_ACTIVE="local"; .\gradlew.bat :member-management-service:bootRun           # MS-01, 8081
$env:SPRING_PROFILES_ACTIVE="local"; .\gradlew.bat :core-savings-service:bootRun                # MS-03, 8083
$env:SPRING_PROFILES_ACTIVE="local"; .\gradlew.bat :interest-and-contributions-service:bootRun  # MS-04, 8084
$env:SPRING_PROFILES_ACTIVE="local"; .\gradlew.bat :teller-transactions-service:bootRun         # MS-08, 8088
```

A `bootRun` stays at about 80 % while the service runs. Check that all five answer `UP`:

```powershell
"8097/auth","8081","8083","8084","8088" | ForEach-Object { "$_ " + (Invoke-RestMethod "http://localhost:$_/actuator/health/readiness").status }
```

### 4. Web client

The app reaches the backend through its proxy, and the staff work in it. `adb reverse` connects over
IPv4, so keep `--host`:

```powershell
pnpm --filter @solidariaplus/web dev --host 127.0.0.1
```

### 5. Connect the phone and start Metro

```powershell
adb reverse tcp:5173 tcp:5173   # web, sign-in and APIs
adb reverse tcp:4566 tcp:4566   # LocalStack (certificates)
adb reverse tcp:8082 tcp:8082   # Metro (8081 is MS-01)

cd apps\mobile
$env:EXPO_PUBLIC_ISSUER="http://localhost:5173/auth"
$env:EXPO_PUBLIC_API_ENDPOINT="http://localhost:5173/api"
pnpm exec expo start --dev-client --port 8082 --clear
```

Press `a`, or open SolidariaPlus on the phone and enter `http://localhost:8082`. The two variables win
over a `.env.local` that points to QA. Run `adb reverse` again after unplugging the phone.

### 6. Data to try it

Staff sign in at <http://localhost:5173> with `local-staff-password` (or `STAFF_LOCAL_PASSWORD` of
`.env`) and enrol an authenticator the first time: teller `ana.prue01`, board `fernanda.prue19`. Use a
private window for the second one.

1. **Member:** the teller registers the candidate, the board admits them and the teller issues an
   activation code. In the app: "Iniciar sesión" → "Activa tu cuenta con el código de ventanilla".
2. **Till:** tellers need an open one and MS-09, which opens them, does not exist yet. Once a day:

   ```powershell
   @'
   UPDATE session_replica SET status = 'CLOSED', closed_at = now()
    WHERE teller_sub = '01930000-0000-7000-8000-000000000001' AND status = 'OPEN';
   INSERT INTO session_replica (session_id, teller_sub, station_id, opening_cash_cents, business_date, status, opened_at)
   VALUES (gen_random_uuid(), '01930000-0000-7000-8000-000000000001', 'ST-01', 200000,
           (now() AT TIME ZONE 'America/Guayaquil')::date, 'OPEN', now());
   '@ | docker compose --profile identity exec -T postgres psql -U postgres -d teller_transactions -v ON_ERROR_STOP=1
   ```

3. **Receipts and withdrawal:** the teller records a deposit for the member in the web window; it shows
   in **Recibos**. For a withdrawal the member taps "Retirar en ventanilla" and the teller types the code.

### Stop

`Ctrl+C` in every terminal, then:

```powershell
adb reverse --remove-all
docker compose --profile identity down   # add -v to also delete the data
```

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
- On Windows the script builds in `C:\spb` (`SOLIDARIA_BUILD_DIR`) and needs ninja ≥ 1.12.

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

**Windows "path too long"** (`CreateProcess error=2`, `ninja: error`). Do not run `expo run:android` in
the repository: `apk:local` builds in `C:\spb`. It needs ninja 1.12 or newer (`winget install Ninja-build.Ninja`,
the one of CLion, or `SOLIDARIA_NINJA`) and Windows long paths enabled.

**`I/O error while hashing` from Turbo** (`os error 33`): a Gradle daemon locks a cache file. `turbo.json`
leaves those caches out; if it shows up with another file, run `.\gradlew.bat --stop`.

**A service does not start** because its port is taken: see [Local ports](../../README.md#local-ports).

**MS-01 repeats `Screening failed`**: LocalStack restarted and lost the restricted lists that the
database still names. It only retries the screening; the app and the admissions work.

**`adb devices` says `offline` or `unauthorized`**: unplug the phone, run `adb kill-server`, plug it in
and accept the USB debugging dialog.

**Sign-out:** the browser tab stays open until closed, because `solidaria-mobile` has no post-logout
redirect.
