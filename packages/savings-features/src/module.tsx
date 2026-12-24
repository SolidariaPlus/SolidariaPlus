import {
  RequireAuth,
  ROLES,
  satisfies,
  type AppModule,
  type HomeContext,
} from "@solidariaplus/app-features";
import { SurfaceCard } from "@solidariaplus/ui";
import { Stack, Typography } from "@mui/material";
import { Route } from "react-router";
import { CAN_VIEW_ANY_ACCOUNT, CAN_VIEW_OWN_ACCOUNT } from "./access";
import { MySavingsSection } from "./HomeSections";
import { LookupForm } from "./LookupForm";
import { LookupPage } from "./LookupPage";
import { MemberSavingsPage } from "./MemberSavingsPage";
import { MySavingsPage } from "./MySavingsPage";
import { SavingsProvider, type SavingsApis } from "./SavingsContext";

export { MemberSavingsPanel } from "./MemberSavingsPanel";

function SavingsSections({ shownRoles }: HomeContext) {
  return shownRoles.includes(ROLES.member) ? <MySavingsSection /> : null;
}

function SavingsCards({ claims, shownRoles }: HomeContext) {
  const staff = shownRoles.some((role) => CAN_VIEW_ANY_ACCOUNT.roles?.includes(role));
  if (!staff || !satisfies(claims, CAN_VIEW_ANY_ACCOUNT)) return null;
  return (
    <SurfaceCard>
      <Stack spacing={1.5}>
        <Typography variant="h3" component="h2">
          Cuenta de ahorros de un socio
        </Typography>
        <LookupForm />
      </Stack>
    </SurfaceCard>
  );
}

/** Balances and statements of the savings accounts, and their rebuild (MS-03). */
export function createSavingsModule(apis: SavingsApis): AppModule {
  return {
    id: "savings",
    Provider: ({ children }) => <SavingsProvider apis={apis}>{children}</SavingsProvider>,
    routes: (
      <>
        <Route
          path="/savings"
          element={
            <RequireAuth requirement={CAN_VIEW_OWN_ACCOUNT}>
              <MySavingsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/savings/lookup"
          element={
            <RequireAuth requirement={CAN_VIEW_ANY_ACCOUNT}>
              <LookupPage />
            </RequireAuth>
          }
        />
        <Route
          path="/members/:memberId/savings"
          element={
            <RequireAuth requirement={CAN_VIEW_ANY_ACCOUNT}>
              <MemberSavingsPage />
            </RequireAuth>
          }
        />
      </>
    ),
    HomeSections: SavingsSections,
    HomeCards: SavingsCards,
    navItems: (claims) => [
      ...(satisfies(claims, CAN_VIEW_OWN_ACCOUNT) ? [{ label: "Mi cuenta", to: "/savings" }] : []),
      ...(satisfies(claims, CAN_VIEW_ANY_ACCOUNT)
        ? [{ label: "Cuentas de ahorros", to: "/savings/lookup" }]
        : []),
    ],
  };
}
