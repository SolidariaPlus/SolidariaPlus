import type { AppModule } from "@solidariaplus/app-features";
import type { AuthClient } from "@solidariaplus/auth";
import { BrowserRouter } from "react-router";
import { AppProviders } from "./AppProviders";
import { AppRoutes } from "./AppRoutes";

export interface AppProps {
  readonly authClient: AuthClient;
  readonly modules: readonly AppModule[];
  readonly sessionStorage: Storage;
}

export function App({ authClient, modules, sessionStorage }: AppProps) {
  return (
    <AppProviders authClient={authClient} modules={modules} sessionStorage={sessionStorage}>
      <BrowserRouter>
        <AppRoutes sessionStorage={sessionStorage} modules={modules} />
      </BrowserRouter>
    </AppProviders>
  );
}
