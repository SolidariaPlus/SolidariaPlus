import { CssBaseline, ThemeProvider } from "@mui/material";
import { AuthProvider, ModuleProviders, type AppModule } from "@solidariaplus/app-features";
import type { AuthClient } from "@solidariaplus/auth";
import { solidariaTheme } from "@solidariaplus/ui/theme";
import type { ReactNode } from "react";

export interface AppProvidersProps {
  readonly authClient: AuthClient;
  readonly modules: readonly AppModule[];
  readonly sessionStorage?: Storage;
  readonly children: ReactNode;
}

export function AppProviders({ authClient, modules, sessionStorage, children }: AppProvidersProps) {
  return (
    <ThemeProvider theme={solidariaTheme}>
      <CssBaseline />
      <AuthProvider client={authClient} sessionStorage={sessionStorage}>
        <ModuleProviders modules={modules}>{children}</ModuleProviders>
      </AuthProvider>
    </ThemeProvider>
  );
}
