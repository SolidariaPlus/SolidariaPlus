import type { AuthClient } from "@solidariaplus/auth";
import { createFakeIdentityApi, createFakeMemberApi } from "@solidariaplus/app-features/testing";
import type { IdentityAccessApi } from "@solidariaplus/identity-api";
import type { MemberManagementApi } from "@solidariaplus/member-api";
import { render } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { AppProviders } from "../app/AppProviders";
import { AppRoutes } from "../app/AppRoutes";

export interface RenderAppOptions {
  readonly path: string;
  readonly state?: unknown;
  readonly identityApi?: IdentityAccessApi;
  readonly memberApi?: MemberManagementApi;
}

export function renderApp(
  client: AuthClient,
  {
    path,
    state,
    identityApi = createFakeIdentityApi(),
    memberApi = createFakeMemberApi(),
  }: RenderAppOptions,
) {
  return render(
    <AppProviders
      authClient={client}
      identityApi={identityApi}
      memberApi={memberApi}
      sessionStorage={sessionStorage}
    >
      <MemoryRouter initialEntries={[{ pathname: path, state }]}>
        <AppRoutes sessionStorage={sessionStorage} />
      </MemoryRouter>
    </AppProviders>,
  );
}
