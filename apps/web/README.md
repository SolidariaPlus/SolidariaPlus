# @solidariaplus/web

Web client of Solidaria+: a React 19 single-page application built with Vite and Material UI. Users sign
in through the identity-access-service (MS-17) and land on a dashboard for their role.

## Contents

- [Stack](#stack)
- [Getting started](#getting-started)
- [Configuration](#configuration)
- [Authentication](#authentication)
- [Routes and access control](#routes-and-access-control)
- [Project structure](#project-structure)
- [Scripts](#scripts)
- [Troubleshooting](#troubleshooting)

## Stack

| Concern      | Choice                                                                        |
| ------------ | ----------------------------------------------------------------------------- |
| UI           | React 19, Material UI 9, shared theme and components from `@solidariaplus/ui` |
| Routing      | React Router                                                                  |
| Sign-in      | `@solidariaplus/auth` (OAuth 2.1 authorization code flow with PKCE)           |
| Identity API | `@solidariaplus/identity-api`                                                 |
| Member API   | `@solidariaplus/member-api` (GraphQL of MS-01)                                |
| Build        | Vite                                                                          |
| Tests        | Vitest, Testing Library, jsdom                                                |

## Getting started

Prerequisites: Node.js 24, pnpm 11, Java 21 and Docker. Run every command from the repository root.

1. Start the dependencies, build the sign-in pages that MS-17 serves, and start the identity service
   and the member service, each in its own terminal:

   ```bash
   docker compose --profile identity up -d --wait
   pnpm install
   pnpm turbo run build --filter=@solidariaplus/auth-portal...
   SPRING_PROFILES_ACTIVE=local ./gradlew :identity-access-service:bootRun
   SPRING_PROFILES_ACTIVE=local ./gradlew :member-management-service:bootRun
   ```

2. Install the packages, build the shared libraries and start the web client:

   ```bash
   pnpm install
   pnpm turbo run build --filter=@solidariaplus/web^...
   pnpm --filter @solidariaplus/web dev
   ```

3. Open <http://localhost:5173>.

### Local accounts

The local profile uses a synthetic staff directory. The password of every account is
`STAFF_LOCAL_PASSWORD` from your `.env` file. On the first sign-in each user enrolls a TOTP
authenticator by scanning the QR code.

| Account            | Role                | Function   | Dashboard     |
| ------------------ | ------------------- | ---------- | ------------- |
| `ana.prue01`       | Teller              |            | `/teller`     |
| `luis.fict02`      | Teller              |            | `/teller`     |
| `fernanda.prue19`  | Board               | President  | `/board`      |
| `esteban.fict20`   | Board               | Compliance | `/board`      |
| `daniela.prue13`   | Board               |            | `/board`      |
| `isabel.ejem21`    | Accountant          |            | `/accounting` |
| `sebastian.fict26` | External consultant |            | `/consulting` |

Staff are preloaded; members are not. A person becomes a member through the registration process:

1. A teller registers the candidate (`/members/new`).
2. The common bond is certified. With the `local` and `qa` profiles MS-01 simulates this decision of
   MS-02 within a few seconds.
3. A director admits the candidate with a certificate number (record of the member, `/members`).
4. MS-17 creates the account; a teller issues an activation code (`/activation-codes/new`).
5. The member activates the account at `/auth/activate` with the full member number (for example
   `000001`) and signs in to `/member`.

## Configuration

The application loads `public/runtime-config.json` when it starts, so the same build can run in any
environment.

```json
{
  "issuer": "http://localhost:5173/auth",
  "clientId": "solidaria-web",
  "redirectUri": "http://localhost:5173/callback",
  "apiEndpoint": "http://localhost:5173/api",
  "scopes": ["openid", "offline_access"]
}
```

During development Vite proxies `/auth` to the identity service and
`/api/membership/member-management` to the member service, which keeps the browser on a single origin.
Set `IDENTITY_ACCESS_URL` (default `http://localhost:8097`) or `MEMBER_MANAGEMENT_URL` (default
`http://localhost:8081`) to change the targets.

## Authentication

1. A visitor without a session is sent to `/signin`, which redirects to the authorization endpoint of
   MS-17 with a PKCE challenge.
2. MS-17 serves the sign-in and second-factor pages (`apps/auth-portal`). The web client never handles
   passwords.
3. MS-17 redirects to `/callback`, where the client exchanges the code for tokens and opens the dashboard
   of the user's role.
4. The access token stays in memory. The refresh token is an HttpOnly `__Host-refresh` cookie that
   JavaScript cannot read, so a page reload restores the session.

Staff sessions last up to 10 hours and member web sessions up to 12 hours.

## Routes and access control

| Route                         | Access                                     |
| ----------------------------- | ------------------------------------------ |
| `/signin`, `/callback`        | Public                                     |
| `/signin-error`               | Public                                     |
| `/signed-out`                 | Public                                     |
| `/session-expired`            | Public                                     |
| `/`                           | Signed in; redirects to the role dashboard |
| `/member`                     | `MEMBER`                                   |
| `/teller`                     | `TELLER`                                   |
| `/board`                      | `BOARD`                                    |
| `/accounting`                 | `ACCOUNTANT`                               |
| `/consulting`                 | `EXTERNAL_CONSULTANT`                      |
| `/members`                    | `TELLER`, `BOARD`                          |
| `/members/new`                | `TELLER`                                   |
| `/members/:memberId`          | `TELLER`, `BOARD`                          |
| `/activation-codes/new`       | `TELLER`                                   |
| `/staff/authenticator-resets` | `BOARD` with `PRESIDENT` or `COMPLIANCE`   |
| `/forbidden`                  | Signed in                                  |

Route guards only improve the user experience. The services enforce authorization on every request.

Dashboards show the register of MS-01: counts for directors, the member actions for tellers and the
own membership for a member. Accounting only shows the placeholder for its future modules. The register
carries no names or other personal data. Savings, credit, cash and accounting appear once their services
exist.

## Project structure

```
apps/web/
├── public/runtime-config.json   # Environment configuration loaded at runtime
├── src/
│   ├── app/                     # Providers and route table
│   ├── features/
│   │   ├── auth/                # Context, guards, pages, platform adapter, roles
│   │   ├── home/                # Role dashboards and forbidden page
│   │   ├── shell/               # Header, page title, sign-out dialog
│   │   ├── activation-codes/    # Teller: issue member activation codes
│   │   ├── members/             # Member register, registration, admission and lifecycle
│   │   ├── staff-authenticator/ # Board: reset a staff second factor
│   │   └── identity/            # Identity API context
│   ├── shared/                  # Formatting helpers
│   ├── test/                    # Test doubles and render helpers
│   └── main.tsx                 # Entry point
└── vite.config.ts               # Dev server, proxy and test setup
```

## Scripts

| Command                                      | Description                 |
| -------------------------------------------- | --------------------------- |
| `pnpm --filter @solidariaplus/web dev`       | Development server on 5173  |
| `pnpm --filter @solidariaplus/web build`     | Type check and build `dist` |
| `pnpm --filter @solidariaplus/web preview`   | Serve the built application |
| `pnpm --filter @solidariaplus/web test`      | Run the tests               |
| `pnpm --filter @solidariaplus/web lint`      | Run ESLint                  |
| `pnpm --filter @solidariaplus/web typecheck` | Run the type checker        |
| `pnpm --filter @solidariaplus/web clean`     | Remove `dist`               |

## Troubleshooting

| Symptom                                      | Cause and fix                                                                                                                                               |
| -------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Error 500 after submitting the second factor | The stored TOTP secret was encrypted with a key that no longer exists. Set `totp_secret_enc` to `null` for that account in `identity_access` and re-enroll. |
| The authenticator code is always rejected    | Delete old Solidaria+ entries in the authenticator app and check the device clock.                                                                          |
| `Port 5173 is already in use`                | Stop the other process. The port is fixed because it is part of the registered redirect URI.                                                                |
| `Cannot find module '@solidariaplus/auth'`   | Build the shared libraries (step 2 of [Getting started](#getting-started)).                                                                                 |
| The sign-in page is blank                    | Build the sign-in pages before starting MS-17 (step 1 of [Getting started](#getting-started)).                                                              |
| Member screens cannot connect                | Start `member-management-service` (port 8081).                                                                                                              |

## End-to-end tests

`pnpm --filter @solidariaplus/web e2e` runs Playwright (Chromium) against the dev server and a fake gateway, so no
backend is needed. `e2e/auth` and `e2e/members` are separate (`E2E_DOMAIN=auth`). `BASE_URL` (and `ORIGIN_VERIFY`)
point the public checks at a deployed environment. First time: `pnpm exec playwright install chromium`.
