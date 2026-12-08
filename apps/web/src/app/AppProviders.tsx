import { CssBaseline, ThemeProvider } from "@mui/material";
import type { AuthClient } from "@solidariaplus/auth";
import type { IdentityAccessApi } from "@solidariaplus/identity-api";
import type { MemberManagementApi } from "@solidariaplus/member-api";
import { solidariaTheme } from "@solidariaplus/ui/theme";
import type { ReactNode } from "react";
import { AuthProvider } from "../features/auth/context/AuthContext";
import { IdentityApiProvider } from "../features/identity/IdentityApiContext";
import { MemberApiProvider } from "../features/members/MemberApiContext";

export interface AppProvidersProps {
  readonly authClient: AuthClient;
  readonly identityApi: IdentityAccessApi;
  readonly memberApi: MemberManagementApi;
  readonly sessionStorage?: Storage;
  readonly children: ReactNode;
}

export function AppProviders({
  authClient,
  identityApi,
  memberApi,
  sessionStorage,
  children,
}: AppProvidersProps) {
  return (
    <ThemeProvider theme={solidariaTheme}>
      <CssBaseline />
      <AuthProvider client={authClient} sessionStorage={sessionStorage}>
        <IdentityApiProvider api={identityApi}>
          <MemberApiProvider api={memberApi}>{children}</MemberApiProvider>
        </IdentityApiProvider>
      </AuthProvider>
    </ThemeProvider>
  );
}
