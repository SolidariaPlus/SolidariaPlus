import type { AuthClient } from "@solidariaplus/auth";
import { render } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { AppProviders } from "../app/AppProviders";
import { AppRoutes } from "../app/AppRoutes";
import { createModules, type ModuleApis } from "../app/modules";
import { createFakeApis } from "../app/modules.testing";

export interface RenderAppOptions extends Partial<ModuleApis> {
  readonly path: string;
  readonly state?: unknown;
}

export function renderApp(client: AuthClient, { path, state, ...apis }: RenderAppOptions) {
  const modules = createModules(client, { ...createFakeApis(), ...apis });
  return render(
    <AppProviders authClient={client} modules={modules} sessionStorage={sessionStorage}>
      <MemoryRouter initialEntries={[{ pathname: path, state }]}>
        <AppRoutes sessionStorage={sessionStorage} modules={modules} />
      </MemoryRouter>
    </AppProviders>,
  );
}
