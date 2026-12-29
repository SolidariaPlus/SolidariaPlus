import { ThemeProvider } from "@mui/material";
import {
  AuthProvider,
  ModuleProviders,
  protectedRoutes,
  type AppModule,
} from "@solidariaplus/app-features";
import { claimsFor, createFakeAuthClient } from "@solidariaplus/app-features/testing";
import { createFakeMemberApi } from "@solidariaplus/members-features/testing";
import { createFakeSavingsApi } from "@solidariaplus/savings-features/testing";
import { solidariaTheme } from "@solidariaplus/ui/theme";
import { configure, render } from "@testing-library/react";
import { MemoryRouter, Routes } from "react-router";
import { createTellerModule } from "./module";
import { createFakeTellerApi } from "./testing";

// The first render is slow when the whole monorepo is being checked at once.
configure({ asyncUtilTimeout: 10_000 });

export function fakeApis() {
  return {
    tellerApi: createFakeTellerApi(),
    memberApi: createFakeMemberApi(),
    savingsApi: createFakeSavingsApi(),
  };
}

export function renderAs(
  role: string,
  path: string,
  apis = fakeApis(),
  modules: readonly AppModule[] = [createTellerModule(apis)],
) {
  const client = createFakeAuthClient(
    claimsFor({
      roles: [role],
      memberId: role === "MEMBER" ? "0193a1b2-0000-7000-8000-000000000001" : undefined,
    }),
  );
  const view = render(
    <ThemeProvider theme={solidariaTheme}>
      <AuthProvider client={client} sessionStorage={sessionStorage}>
        <ModuleProviders modules={modules}>
          <MemoryRouter initialEntries={[path]}>
            <Routes>{protectedRoutes({ sessionStorage, modules })}</Routes>
          </MemoryRouter>
        </ModuleProviders>
      </AuthProvider>
    </ThemeProvider>,
  );
  return { ...view, ...apis };
}

export const plain = (content: string | null | undefined) => (content ?? "").replace(/\s/g, " ");
