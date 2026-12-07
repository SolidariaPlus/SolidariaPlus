import type { AuthClient } from "@solidariaplus/auth";
import type { IdentityAccessApi } from "@solidariaplus/identity-api";
import type { MemberManagementApi } from "@solidariaplus/member-api";
import { BrowserRouter } from "react-router";
import { AppProviders } from "./AppProviders";
import { AppRoutes } from "./AppRoutes";

export interface AppProps {
  readonly authClient: AuthClient;
  readonly identityApi: IdentityAccessApi;
  readonly memberApi: MemberManagementApi;
  readonly sessionStorage: Storage;
}

export function App({ authClient, identityApi, memberApi, sessionStorage }: AppProps) {
  return (
    <AppProviders
      authClient={authClient}
      identityApi={identityApi}
      memberApi={memberApi}
      sessionStorage={sessionStorage}
    >
      <BrowserRouter>
        <AppRoutes sessionStorage={sessionStorage} />
      </BrowserRouter>
    </AppProviders>
  );
}
