import { Button } from "@mui/material";
import {
  AuthProvider,
  FullPageProgress,
  ModuleProviders,
  createIdentityModule,
} from "@solidariaplus/app-features";
import type { AuthClient, AuthRuntimeConfig } from "@solidariaplus/auth";
import { createIdentityAccessApi } from "@solidariaplus/identity-api";
import { createMemberManagementApi } from "@solidariaplus/member-api";
import { createMembersModule } from "@solidariaplus/members-features";
import { SESSION_DURATION_ASIDE, StatusScreen } from "@solidariaplus/ui";
import type { DesktopBridge } from "@shared/ipc";
import { useCallback, useEffect, useMemo, useState } from "react";
import { HashRouter } from "react-router";
import { AppRoutes } from "./AppRoutes";
import { createDesktopAuthClient } from "./auth/desktop-auth-client";

// Refresh token lifetime of the solidaria-desktop client in MS-17.
const DESKTOP_SESSION_HOURS = 10;

type Startup =
  | { readonly status: "loading" }
  | { readonly status: "unreachable" }
  | { readonly status: "ready"; readonly client: AuthClient };

async function connect(bridge: DesktopBridge): Promise<Startup> {
  const config: AuthRuntimeConfig = await bridge.getConfig();
  const restored = await bridge.restoreSession();
  // Without network the stored session may still be good, so do not ask for the password.
  if (!restored.ok) return { status: "unreachable" };
  return { status: "ready", client: createDesktopAuthClient(config, bridge, restored.value) };
}

export function App({ bridge }: { readonly bridge: DesktopBridge }) {
  const [startup, setStartup] = useState<Startup>({ status: "loading" });

  const start = useCallback(() => {
    connect(bridge)
      .catch((): Startup => ({ status: "unreachable" }))
      .then(setStartup);
  }, [bridge]);

  useEffect(start, [start]);

  if (startup.status === "loading") return <FullPageProgress message="Abriendo Solidaria+…" />;
  if (startup.status === "unreachable") {
    return (
      <StatusScreen
        tone="warning"
        title="No pudimos conectar con el servidor"
        description="Revisa tu conexión a internet. Tu sesión sigue guardada en este equipo."
        action={
          <Button
            variant="contained"
            size="large"
            onClick={() => {
              setStartup({ status: "loading" });
              start();
            }}
          >
            Reintentar
          </Button>
        }
        aside={SESSION_DURATION_ASIDE}
      />
    );
  }
  return <Session client={startup.client} />;
}

function Session({ client }: { readonly client: AuthClient }) {
  const modules = useMemo(
    () => [
      createMembersModule(
        createMemberManagementApi({ apiEndpoint: client.config.apiEndpoint, fetch: client.fetch }),
      ),
      createIdentityModule(
        createIdentityAccessApi({ baseUrl: client.config.issuer, fetch: client.fetch }),
      ),
    ],
    [client],
  );

  return (
    <AuthProvider
      client={client}
      sessionStorage={window.sessionStorage}
      memberSessionHours={DESKTOP_SESSION_HOURS}
    >
      <ModuleProviders modules={modules}>
        <HashRouter>
          <AppRoutes sessionStorage={window.sessionStorage} modules={modules} />
        </HashRouter>
      </ModuleProviders>
    </AuthProvider>
  );
}
