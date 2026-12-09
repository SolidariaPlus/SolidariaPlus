import { ThemeProvider } from "@mui/material";
import {
  AuthProvider,
  ModuleProviders,
  createIdentityModule,
  protectedRoutes,
  type AppModule,
} from "@solidariaplus/app-features";
import { createFakeIdentityApi } from "@solidariaplus/app-features/testing";
import type { AuthClient } from "@solidariaplus/auth";
import type { IdentityAccessApi } from "@solidariaplus/identity-api";
import type { MemberManagementApi } from "@solidariaplus/member-api";
import { solidariaTheme } from "@solidariaplus/ui/theme";
import { render } from "@testing-library/react";
import { MemoryRouter, Routes } from "react-router";
import { createMembersModule } from "../module";
import { createFakeMemberApi } from "../testing";

export interface RenderMembersOptions {
  readonly path: string;
  readonly state?: unknown;
  readonly identityApi?: IdentityAccessApi;
  readonly memberApi?: MemberManagementApi;
}

/** The screens of the member register inside the shared shell, without a web or desktop client. */
export function renderMembers(
  client: AuthClient,
  {
    path,
    state,
    identityApi = createFakeIdentityApi(),
    memberApi = createFakeMemberApi(),
  }: RenderMembersOptions,
) {
  const modules: AppModule[] = [createMembersModule(memberApi), createIdentityModule(identityApi)];
  return render(
    <ThemeProvider theme={solidariaTheme}>
      <AuthProvider client={client} sessionStorage={sessionStorage}>
        <ModuleProviders modules={modules}>
          <MemoryRouter initialEntries={[{ pathname: path, state }]}>
            <Routes>{protectedRoutes({ sessionStorage, modules })}</Routes>
          </MemoryRouter>
        </ModuleProviders>
      </AuthProvider>
    </ThemeProvider>,
  );
}
