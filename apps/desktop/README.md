# SolidariaPlus desktop (Windows)

Electron client for Windows with the same screens as the web client (KAN-78). It signs in inside the
application and reaches MS-17 (identity access), MS-01 (member management), MS-03 (core
savings), MS-04 (interest and contributions) and MS-08 (teller transactions) through the API Gateways
of each environment. The only release artifact is a Windows x64 installer (`.exe`).

## Structure

```
apps/desktop
├── environments/      Server URL of dev (qa and prod come from SOLIDARIA_PUBLIC_ORIGIN)
├── scripts/           environment.mjs, dist.mjs (installer), e2e.mjs
├── src/main/          Electron main process: sign-in window, session, API calls, IPC
├── src/preload/       The bridge exposed to the renderer
├── src/renderer/      React application (desktop-only screens and wiring)
├── src/shared/        IPC contract
└── tests/e2e/         Playwright against a fake gateway
```

Screens, guards and routes shared with the web live in
[`packages/app-features`](../../packages/app-features/README.md). A change there affects both clients.

Savings come from [`packages/savings-features`](../../packages/savings-features/README.md): a member
reads their balance and statement, staff look up any account and the board rebuilds a balance.

Dues and interest come from [`packages/contributions-features`](../../packages/contributions-features/README.md),
the same screens as the web: a member reads their dues, the teller and the board look up any member, the board
sets the rate and issues extraordinary dues, and the accountant reconciles the interest of a month.

The teller window comes from [`packages/teller-features`](../../packages/teller-features/README.md):
the teller takes deposits, collects dues, pays withdrawals and asks for reversals, the board authorizes
them, and a member takes a withdrawal code and reads their receipts. Receipts print through the
Windows dialog, without the side menu.

## Desktop layout

The side menu replaces the top bar of the web (`src/renderer/src/shell/`). The window reopens where
it was left.

| Shortcut                              | Action                        |
| ------------------------------------- | ----------------------------- |
| `Ctrl` + `1` … `9`                    | Open that section of the menu |
| `Alt` + `←`, or the mouse back button | Previous screen               |

## Requirements

Windows 10 or 11, Node 24 and pnpm (versions in `.tool-versions`).

## Environments

The server is compiled into the application, so an installed app cannot be pointed elsewhere.

| Environment | Servers                                                 | Application name  |
| ----------- | ------------------------------------------------------- | ----------------- |
| dev         | Local, through the web dev server at `localhost:5173`   | SolidariaPlus Dev |
| qa          | QA HTTP API; requires `SOLIDARIA_PUBLIC_ORIGIN`         | SolidariaPlus QA  |
| prod        | Production HTTP API; requires `SOLIDARIA_PUBLIC_ORIGIN` | SolidariaPlus     |

The three install side by side and do not share the session.

No qa or prod URL is committed, because it belongs to the AWS account. The pipeline passes the
`PUBLIC_ORIGIN` variable of the `qa` or `production` GitHub environment (`gh variable set PUBLIC_ORIGIN
--env qa --body <invoke URL>`); a local build sets `SOLIDARIA_PUBLIC_ORIGIN` itself.

MS-03, MS-04 and MS-08 run in account slot A2 behind its own HTTP API. Set `SAVINGS_ORIGIN` in the same GitHub
environment to that invoke URL (`SOLIDARIA_SAVINGS_ORIGIN` in a local build) to call it directly. Without
it the calls go to `PUBLIC_ORIGIN`, which works only where its HTTP API forwards `/api/savings` and
`/api/cash` to A2
(`remote_apis` in `infra/terraform/envs/<env>/a1`): set in QA, not yet in Production.

## Development

```powershell
pnpm install
pnpm --filter "@solidariaplus/desktop^..." build
pnpm --filter @solidariaplus/desktop exec install-electron   # once
pnpm --filter @solidariaplus/desktop dev
```

`dev` needs the local environment: MS-17, MS-01, MS-03 (for savings), MS-04 (for dues and interest),
MS-08 (for the teller window) and `pnpm --filter @solidariaplus/web dev`, whose
proxy plays the role of the gateway (MS-01 only accepts tokens issued by `localhost:5173/auth`).

To develop against QA instead, without any local service:

```powershell
$env:SOLIDARIA_ENV = "qa"; $env:SOLIDARIA_PUBLIC_ORIGIN = "https://<qa-api-host>"; pnpm --filter @solidariaplus/desktop dev
```

| Goal                 | Command (`pnpm --filter @solidariaplus/desktop …`) |
| -------------------- | -------------------------------------------------- |
| Lint and types       | `lint`, `typecheck`                                |
| Unit tests           | `test`                                             |
| End-to-end tests     | `test:e2e`                                         |
| QA installer         | `dist:qa` (set `SOLIDARIA_PUBLIC_ORIGIN`)          |
| Production installer | `dist:prod` (set `SOLIDARIA_PUBLIC_ORIGIN`)        |

The installer is not code signed: Windows SmartScreen warns on first run ("More info" → "Run
anyway").

## Authentication and security

### Options considered

| Option                                    | How it works                                       | Assessment                                                              |
| ----------------------------------------- | -------------------------------------------------- | ----------------------------------------------------------------------- |
| **A. Window of the application (chosen)** | MS-17 pages in an isolated window, OAuth with PKCE | The user stays in the app; reuses MFA and activation; no backend change |
| B. System browser and loopback            | Opens Edge or Chrome and returns to the app        | The recommendation of RFC 8252: safest, but the user leaves the app     |
| C. Native form                            | Own screens that collect the password              | Needs a password grant in MS-17 and rewriting MFA; OAuth 2.1 removes it |

**Accepted trade-off of option A:** the application hosts the page where the password is typed, so
a tampered build of the app could read it. RFC 8252 prefers option B for that reason. Going back to
B only changes `src/main/auth/`.

### What protects the session

- **Sign-in window** (`auth-window.ts`): sandboxed, no preload, no Node; only navigates within the
  authorization server; denies popups and permissions; its title shows the server host. Its cookies
  live in memory and are cleared after every attempt.
- **Tokens stay in the main process.** The renderer only receives the claims. The refresh token is
  encrypted with `safeStorage` (Windows DPAPI) in the user data folder; the access token is in memory.
- **API calls** go through one IPC channel with an allow-list (`api-forwarder.ts`): the GraphQL
  endpoints of MS-01, MS-03, MS-04 and MS-08 and the two staff operations of MS-17. A new endpoint must be added there.
- **Renderer:** `contextIsolation`, `sandbox`, no Node integration, CSP `connect-src 'self'`, no
  navigation away; external links open in the system browser over HTTPS.
- **One instance only**, because two would rotate the same refresh token and MS-17 would revoke it.
- Sessions last up to 10 hours (`solidaria-desktop` client in MS-17).

Because requests leave from the main process, no CORS change is needed in the services or the API
Gateway.

## CI/CD

| Stage      | Trigger                                                          | Workflow           | Result                       |
| ---------- | ---------------------------------------------------------------- | ------------------ | ---------------------------- |
| dev        | PR or push to `dev`, `qa`, `main`                                | `desktop-ci.yml`   | Checks only, nothing stored  |
| QA         | push to `qa` touching `apps/desktop`, `packages` or the lockfile | `deploy-qa.yml`    | Installer in the QA bucket   |
| Production | merge of `qa` into `main`                                        | `promote-prod.yml` | Installer in the prod bucket |

No secrets are needed. QA and production require the self-hosted runner of the account (A1) to be
online; the AWS session does not need to be on to publish, but it does to use the app.

**Versioning:** semantic, from Conventional Commits (`.github/scripts/version.sh`). First release
`1.0.0`; `fix` → patch, `feat` → minor, breaking change → major.

| Git tag                   | Meaning                           |
| ------------------------- | --------------------------------- |
| `desktop-v<version>`      | The released code                 |
| `desktop-qa-v<version>`   | That version was published to QA  |
| `desktop-prod-v<version>` | That version was promoted to prod |

## Installer storage (AWS S3)

Same private buckets as the Android app, under `desktop/` (`.github/scripts/releases-bucket.sh`):

| Environment | Bucket                                           | Objects                                                                                                |
| ----------- | ------------------------------------------------ | ------------------------------------------------------------------------------------------------------ |
| QA          | `solidaria-qa-a1-mobile-releases-<account-id>`   | `desktop/solidariaplus-qa-v<version>.exe` (and `.sha256`)<br>`desktop/solidariaplus-qa-latest.exe`     |
| Production  | `solidaria-prod-a1-mobile-releases-<account-id>` | `desktop/solidariaplus-prod-v<version>.exe` (and `.sha256`)<br>`desktop/solidariaplus-prod-latest.exe` |

Download the latest QA installer (needs current AWS Academy credentials):

```powershell
$account = aws sts get-caller-identity --profile solidaria-qa-a1 --query Account --output text
$bucket = "solidaria-qa-a1-mobile-releases-$account"
aws s3 ls "s3://$bucket/desktop/" --profile solidaria-qa-a1
aws s3 cp "s3://$bucket/desktop/solidariaplus-qa-latest.exe" . --profile solidaria-qa-a1
```

## Troubleshooting

| Symptom                                           | Cause and fix                                                                                                             |
| ------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------- |
| "No pudimos conectar con el servidor"             | The AWS session of the environment is off, or the HTTP API URL changed (rebuild)                                          |
| The sign-in window shows a gateway error          | Same as above; close the window and retry                                                                                 |
| `dist:*` fails with "Cannot create symbolic link" | `CI=true` is set locally without Developer Mode; unset it                                                                 |
| `test:e2e` fails to start the fake gateway        | Port 5199 is in use                                                                                                       |
| `dev` cannot find Electron                        | Run `pnpm --filter @solidariaplus/desktop exec install-electron`                                                          |
| Closes at start with `install_dir_access.cc`      | The install folder lacks `ALL APPLICATION PACKAGES`; the installer grants it (`build-resources/installer.nsh`). Reinstall |
