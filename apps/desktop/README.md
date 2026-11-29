# SolidariaPlus Desktop Client

Electron-based desktop application for SolidariaPlus with secure OAuth2/OIDC authentication via PKCE and loopback redirect. The refresh token is encrypted with Electron's `safeStorage` and never leaves the main process.

## Architecture Overview

```
┌─────────────────────────────────────────────────────────────────────┐
│                         MAIN PROCESS                                 │
│  ┌─────────────────┐  ┌─────────────────┐  ┌─────────────────────┐ │
│  │ Loopback Server │  │  SafeStorage    │  │ Session Manager     │ │
│  │ (Ephemeral Port)│  │  (Refresh Token)│  │ (Access Token)      │ │
│  └────────┬────────┘  └────────┬────────┘  └──────────┬──────────┘ │
│           │                    │                        │           │
│           └────────────────────┼────────────────────────┘           │
│                                ▼                                   │
│                   ┌─────────────────────┐                          │
│                   │ IPC Handlers        │                          │
│                   │ (auth, session,     │                          │
│                   │  sign-out, config)  │                          │
│                   └──────────┬──────────┘                          │
└──────────────────────────────┼──────────────────────────────────────┘
                               │ contextBridge (preload)
                               ▼
┌─────────────────────────────────────────────────────────────────────┐
│                       RENDERER PROCESS                               │
│  ┌─────────────┐  ┌─────────────┐  ┌─────────────────────────────┐ │
│  │ React App   │  │ Auth UI     │  │ Shell UI                    │ │
│  │ (Sandboxed, │  │ (Sign-in,   │  │ (User role, Board function, │ │
│  │  CSP,       │  │  Sign-out,  │  │  Sign-out all sessions)     │ │
│  │  No Node)   │  │  Session)   │  │                             │ │
│  └─────────────┘  └─────────────┘  └─────────────────────────────┘ │
└─────────────────────────────────────────────────────────────────────┘
```

### Key Security Features

- **Context Isolation**: `contextIsolation: true`, `nodeIntegration: false`, `sandbox: true`
- **Content Security Policy**: Strict CSP restricting `connect-src` to local and production origins
- **Token Storage**: Refresh token encrypted with `safeStorage` (main process only)
- **PKCE Flow**: RFC 8252 §7.3 compliant with ephemeral loopback port
- **No Remote Content**: Renderer loads only local files; authentication via system browser

## Project Structure

```
apps/desktop/
├── build-resources/           # Installer icons and resources
├── src/
│   ├── main/                  # Main process (Node.js + Electron APIs)
│   │   ├── index.ts           # Application entry point
│   │   ├── auth/
│   │   │   ├── loopback-server.ts      # RFC 8252 loopback HTTP server
│   │   │   ├── safe-storage-vault.ts   # safeStorage refresh token vault
│   │   │   ├── electron-platform-adapter.ts  # PlatformAdapter implementation
│   │   │   └── main-auth-client.ts     # Main process AuthClient wrapper
│   │   ├── config/
│   │   │   └── runtime-config.ts       # Multi-environment config loader
│   │   ├── ipc/
│   │   │   └── channels.ts             # IPC channel constants
│   │   └── windows/
│   │       └── window-manager.ts       # Hardened window creation
│   ├── preload/
│   │   └── index.ts           # contextBridge API (narrow surface)
│   ├── renderer/              # Renderer process (React + TypeScript)
│   │   ├── index.html         # Entry HTML with strict CSP
│   │   ├── public/
│   │   │   ├── runtime-config.local.json       # Local development config
│   │   │   ├── runtime-config.qa.json          # QA environment config
│   │   │   └── runtime-config.production.json  # Production config
│   │   └── src/
│   │       ├── main.tsx       # React bootstrap with MUI theme
│   │       ├── App.tsx        # Root component with router
│   │       ├── app/
│   │       │   ├── AppRoutes.tsx      # Protected/public routing
│   │       │   └── AppProviders.tsx   # Context providers
│   │       ├── components/
│   │       │   ├── FullPageProgress.tsx
│   │       │   └── PageHeading.tsx
│   │       └── features/
│   │           ├── auth/
│   │           │   ├── context/
│   │           │   │   └── ElectronAuthContext.tsx
│   │           │   ├── hooks/
│   │           │   │   └── useAuth.ts
│   │           │   └── pages/
│   │           │       ├── SignInRedirectPage.tsx
│   │           │       ├── AuthCallbackPage.tsx
│   │           │       ├── SignInErrorPage.tsx
│   │           │       └── SessionEndedPages.tsx
│   │           └── shell/
│   │               ├── AppShell.tsx
│   │               └── SignOutDialog.tsx
│   └── shared/
│       └── ipc-types.ts       # Shared TypeScript types for IPC
├── tests/
│   └── e2e/
│       └── desktop-auth.spec.ts    # Playwright E2E tests
├── electron.vite.config.ts    # electron-vite configuration
├── playwright.config.ts       # Playwright configuration
├── package.json               # Dependencies and build scripts
├── tsconfig.json              # TypeScript configuration
└── README.md                  # This file
```

## Authentication Flow

1. User clicks **"Sign In"** in renderer
2. Renderer → IPC `auth:signIn` → Main Process
3. Main: Starts loopback server on ephemeral port (e.g., `127.0.0.1:54321`)
4. Main: Builds authorization URL with PKCE, `redirect_uri=http://127.0.0.1:54321/callback`
5. Main: Opens system browser (`shell.openExternal`) to auth-portal
6. User authenticates at auth-portal (web flow)
7. Auth-portal redirects to `http://127.0.0.1:54321/callback?code=...&state=...`
8. Loopback server: Validates `state`, exchanges code for tokens
9. Main: Encrypts `refresh_token` with `safeStorage.write()`
10. Main: Stores `access_token` in memory (SessionManager), notifies renderer via IPC
11. Renderer: Receives access token + claims → authenticated shell

## Prerequisites

- **Node.js**: 24.x (see `.tool-versions`)
- **pnpm**: 11.x
- **Electron**: 45.x (managed via pnpm)

## Development Setup

```bash
# From repository root
pnpm install

# Start development server (with hot reload)
pnpm --filter @solidariaplus/desktop dev
```

This starts:

- Vite dev server for renderer (React + HMR)
- Electron main process with dev tools
- Preload script compilation

## Building for Different Environments

### Local Development Build

```bash
pnpm --filter @solidariaplus/desktop build:local
```

- Uses `runtime-config.local.json` (points to `http://localhost:5173/auth`)
- Output: `apps/desktop/out/`

### QA Build

```bash
pnpm --filter @solidariaplus/desktop build:qa
```

- Uses `runtime-config.qa.json` (points to `https://qa.solidariaplus.ec/auth`)
- Output: `apps/desktop/out/`

### Production Build

```bash
pnpm --filter @solidariaplus/desktop build:prod
```

- Uses `runtime-config.production.json` (points to `https://solidariaplus.ec/auth`)
- Output: `apps/desktop/out/`

### Build Output Structure

```
out/
├── main/
│   └── index.js          # Compiled main process
├── preload/
│   └── index.js          # Compiled preload script
└── renderer/
    ├── index.html        # Renderer entry point
    └── assets/           # JS/CSS/fonts
```

## Creating Installers

### Windows (NSIS)

```bash
pnpm --filter @solidariaplus/desktop exec electron-builder -- --win --x64
```

Output: `apps/desktop/dist/SolidariaPlus Setup <version>.exe`

### macOS (DMG)

```bash
pnpm --filter @solidariaplus/desktop exec electron-builder -- --mac --x64 --arm64
```

Output: `apps/desktop/dist/SolidariaPlus-<version>.dmg`

### Linux (AppImage)

```bash
pnpm --filter @solidariaplus/desktop exec electron-builder -- --linux --x64
```

Output: `apps/desktop/dist/SolidariaPlus-<version>.AppImage`

## Configuration

### Runtime Configuration Files

Each environment has a dedicated config in `src/renderer/public/`:

| File                             | Environment | Issuer                             |
| -------------------------------- | ----------- | ---------------------------------- |
| `runtime-config.local.json`      | Development | `http://localhost:5173/auth`       |
| `runtime-config.qa.json`         | QA          | `https://qa.solidariaplus.ec/auth` |
| `runtime-config.production.json` | Production  | `https://solidariaplus.ec/auth`    |

**Config Schema:**

```json
{
  "issuer": "https://auth.example.com",
  "clientId": "solidaria-desktop",
  "redirectUri": "http://127.0.0.1:0/callback",
  "apiEndpoint": "https://api.example.com",
  "scopes": ["openid", "offline_access"],
  "endpoints": {
    "authorization": "https://auth.example.com/oauth2/authorize",
    "token": "https://auth.example.com/oauth2/token",
    "sessions": "https://auth.example.com/sessions",
    "activation": "https://auth.example.com/activate"
  }
}
```

The `redirectUri` uses port `0` — the OS assigns an ephemeral port at runtime.

## Testing

### Unit Tests

```bash
pnpm --filter @solidariaplus/desktop test
```

### E2E Tests (Playwright)

```bash
# Build first
pnpm --filter @solidariaplus/desktop build:local

# Run Playwright tests
pnpm --filter @solidariaplus/desktop test:e2e
```

Tests cover:

- Staff sign-in flow
- Token renewal
- Sign-out (current session)
- Sign-out (all sessions)

## CI/CD Pipeline

### GitHub Actions Workflows

| Workflow              | Trigger                                     | Purpose                                                   |
| --------------------- | ------------------------------------------- | --------------------------------------------------------- |
| `desktop-ci.yml`      | Push/PR to `qa` or `main` (desktop changes) | Lint, typecheck, build, unit tests, E2E tests             |
| `desktop-release.yml` | Push to `qa` or `main` (desktop changes)    | Build installers for all platforms, create GitHub Release |

### desktop-ci.yml Jobs

1. **lint-and-typecheck** - ESLint + TypeScript compilation
2. **build** - `electron-vite build` for all environments
3. **test-unit** - Vitest unit tests with coverage
4. **test-e2e** - Playwright Electron tests (requires built app)
5. **desktop-ci-passed** - Aggregates results

### desktop-release.yml Jobs

1. **build-windows** - NSIS installer on `windows-latest`
2. **build-macos** - DMG on `macos-latest` (x64 + arm64)
3. **build-linux** - AppImage on `ubuntu-latest`
4. **release** - Creates GitHub Release with all artifacts

### Environment Selection in Pipeline

The pipeline uses `NODE_ENV` to select the runtime config:

```yaml
env:
  NODE_ENV: ${{ github.ref == 'refs/heads/main' && 'production' || 'qa' }}
```

- **main branch** → `NODE_ENV=production` → `runtime-config.production.json`
- **qa branch** → `NODE_ENV=qa` → `runtime-config.qa.json`

The built `out/renderer/public/runtime-config.json` is bundled into the installer.

## Scripts Reference

| Command            | Description                               |
| ------------------ | ----------------------------------------- |
| `pnpm dev`         | Start development with hot reload         |
| `pnpm build`       | Typecheck + build (uses current NODE_ENV) |
| `pnpm build:local` | Build with local config                   |
| `pnpm build:qa`    | Build with QA config                      |
| `pnpm build:prod`  | Build with production config              |
| `pnpm preview`     | Preview built app                         |
| `pnpm lint`        | Run ESLint                                |
| `pnpm typecheck`   | Run `tsc --noEmit`                        |
| `pnpm test`        | Run Vitest unit tests                     |
| `pnpm test:e2e`    | Run Playwright E2E tests                  |
| `pnpm clean`       | Remove `out/` directory                   |

## Dependencies

### Production

- `@solidariaplus/auth` - Shared auth client (workspace)
- `@solidariaplus/ui` - Shared UI components (workspace)
- `react`, `react-dom` - React 19
- `react-router` - Routing v7
- `@mui/material`, `@mui/icons-material` - Material UI

### Development

- `electron` - Electron 45
- `electron-vite` - Vite plugin for Electron
- `electron-builder` - Installer packaging
- `@playwright/test` - E2E testing
- `vitest` - Unit testing
- `cross-env` - Cross-platform env vars

## Troubleshooting

### SafeStorage Not Available

On Linux, `safeStorage` requires a secret storage backend (libsecret, kwallet, gnome-keyring). Ensure one is installed and running.

### Loopback Port Conflicts

The server uses port `0` (OS-assigned). If conflicts occur, check for other apps using ephemeral ports.

### CSP Violations

If auth-portal domain changes, update `connect-src` in `src/renderer/index.html`:

```html
<meta
  http-equiv="Content-Security-Policy"
  content="... connect-src 'self' http://localhost:* https://*.solidariaplus.ec; ..."
/>
```

### TypeScript Errors

Run `pnpm typecheck` to see full diagnostics. Common issues:

- Missing `@mui/material` types → ensure deps installed
- Path alias resolution → check `tsconfig.json` `paths`

## References

- [KAN-2 §5.7](https://...) - Token storage in clients
- [ADR-083](https://...) - Desktop auth architecture decision
- [RFC 8252 §7.3](https://datatracker.ietf.org/doc/html/rfc8252#section-7.3) - Loopback redirect
- [RNF-17-03](https://...) - Refresh token confinement
- [Electron safeStorage](https://www.electronjs.org/docs/latest/api/safe-storage)
- [Electron Security](https://www.electronjs.org/docs/latest/tutorial/security)

## License

Internal use only — SolidariaPlus.
