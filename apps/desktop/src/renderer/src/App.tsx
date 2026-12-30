import { Button } from "@mui/material";
import {
  AuthProvider,
  FullPageProgress,
  ModuleProviders,
  ShellChromeContext,
  createIdentityModule,
} from "@solidariaplus/app-features";
import type { AuthClient } from "@solidariaplus/auth";
import { createContributionsApi } from "@solidariaplus/contributions-api";
import { createContributionsModule, MemberDuesPanel } from "@solidariaplus/contributions-features";
import { createIdentityAccessApi } from "@solidariaplus/identity-api";
import { createMemberManagementApi } from "@solidariaplus/member-api";
import { combineMemberPanels, createMembersModule } from "@solidariaplus/members-features";
import { createSavingsApi } from "@solidariaplus/savings-api";
import { createSavingsModule, MemberSavingsPanel } from "@solidariaplus/savings-features";
import { createTellerApi } from "@solidariaplus/teller-api";
import { createTellerModule, WithdrawBalanceButton } from "@solidariaplus/teller-features";
import { SESSION_DURATION_ASIDE, StatusScreen } from "@solidariaplus/ui";
import type { DesktopBridge, DesktopConfig } from "@shared/ipc";
import { useCallback, useEffect, useMemo, useState } from "react";
import { HashRouter } from "react-router";
import { AppRoutes } from "./AppRoutes";
import { createDesktopAuthClient } from "./auth/desktop-auth-client";
import { SidebarChrome } from "./shell/SidebarChrome";

// Refresh token lifetime of the solidaria-desktop client in MS-17.
const DESKTOP_SESSION_HOURS = 10;

const MemberPanels = combineMemberPanels(MemberSavingsPanel, MemberDuesPanel);

type Startup =
  | { readonly status: "loading" }
  | { readonly status: "unreachable" }
  | {
      readonly status: "ready";
      readonly client: AuthClient;
      readonly savingsApiEndpoint: string;
    };

async function connect(bridge: DesktopBridge): Promise<Startup> {
  const config: DesktopConfig = await bridge.getConfig();
  const restored = await bridge.restoreSession();
  // Without network the stored session may still be good, so do not ask for the password.
  if (!restored.ok) return { status: "unreachable" };
  return {
    status: "ready",
    client: createDesktopAuthClient(config, bridge, restored.value),
    savingsApiEndpoint: config.savingsApiEndpoint,
  };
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
  return <Session client={startup.client} savingsApiEndpoint={startup.savingsApiEndpoint} />;
}

function Session({
  client,
  savingsApiEndpoint,
}: {
  readonly client: AuthClient;
  readonly savingsApiEndpoint: string;
}) {
  const modules = useMemo(() => {
    const memberApi = createMemberManagementApi({
      apiEndpoint: client.config.apiEndpoint,
      fetch: client.fetch,
    });
    const savingsApi = createSavingsApi({ apiEndpoint: savingsApiEndpoint, fetch: client.fetch });
    // MS-04 shares the gateway of MS-03.
    const contributionsApi = createContributionsApi({
      apiEndpoint: savingsApiEndpoint,
      fetch: client.fetch,
    });
    // So does MS-08.
    const tellerApi = createTellerApi({ apiEndpoint: savingsApiEndpoint, fetch: client.fetch });
    return [
      createSavingsModule({ savingsApi, memberApi }, { balanceAction: <WithdrawBalanceButton /> }),
      createContributionsModule({ contributionsApi, memberApi }),
      createTellerModule({ tellerApi, memberApi, savingsApi }),
      createMembersModule(memberApi, { MemberPanel: MemberPanels }),
      createIdentityModule(
        createIdentityAccessApi({ baseUrl: client.config.issuer, fetch: client.fetch }),
      ),
    ];
  }, [client, savingsApiEndpoint]);

  return (
    <AuthProvider
      client={client}
      sessionStorage={window.sessionStorage}
      memberSessionHours={DESKTOP_SESSION_HOURS}
    >
      <ModuleProviders modules={modules}>
        <ShellChromeContext value={SidebarChrome}>
          <HashRouter>
            <AppRoutes sessionStorage={window.sessionStorage} modules={modules} />
          </HashRouter>
        </ShellChromeContext>
      </ModuleProviders>
    </AuthProvider>
  );
}
