import {
  RequireAuth,
  ROLES,
  satisfies,
  type AccessRequirement,
  type AppModule,
  type HomeContext,
} from "@solidariaplus/app-features";
import { ActionCard } from "@solidariaplus/ui";
import type { ReactElement } from "react";
import { Link as RouterLink, Route } from "react-router";
import {
  CAN_ISSUE_EXTRAORDINARY_DUE,
  CAN_RECONCILE_INTEREST,
  CAN_VIEW_MEMBER_DUES,
  CAN_VIEW_OWN_DUES,
  CAN_VIEW_RATES,
} from "./access";
import { ContributionsProvider, type ContributionsApis } from "./ContributionsContext";
import { DuesLookupPage } from "./DuesLookupPage";
import { ExtraordinaryDuePage } from "./ExtraordinaryDuePage";
import { MyDuesSection } from "./HomeSections";
import { MemberDuesPage } from "./MemberDuesPage";
import { MyDuesPage } from "./MyDuesPage";
import { RatesPage } from "./RatesPage";
import { ReconciliationPage } from "./ReconciliationPage";

export { MemberDuesPanel } from "./MemberDuesPanel";

interface Screen {
  readonly path: string;
  readonly requirement: AccessRequirement;
  readonly element: ReactElement;
  /** Entry of the navigation bar; screens without it are reached from other screens. */
  readonly navLabel?: string;
  /** Card of the home page. */
  readonly card?: { readonly description: string; readonly actionLabel: string };
}

const SCREENS: readonly Screen[] = [
  {
    path: "/dues",
    requirement: CAN_VIEW_OWN_DUES,
    element: <MyDuesPage />,
    navLabel: "Mis cuotas",
  },
  {
    path: "/dues/lookup",
    requirement: CAN_VIEW_MEMBER_DUES,
    element: <DuesLookupPage />,
    navLabel: "Cuotas de socios",
    card: { description: "Lo que cada socio tiene pendiente de pago.", actionLabel: "Ver cuotas" },
  },
  {
    path: "/dues/extraordinary",
    requirement: CAN_ISSUE_EXTRAORDINARY_DUE,
    element: <ExtraordinaryDuePage />,
  },
  {
    path: "/members/:memberId/dues",
    requirement: CAN_VIEW_MEMBER_DUES,
    element: <MemberDuesPage />,
  },
  {
    path: "/interest-rates",
    requirement: CAN_VIEW_RATES,
    element: <RatesPage />,
    navLabel: "Tasas de interés",
    card: { description: "La tasa vigente del ahorro y su historial.", actionLabel: "Ver tasas" },
  },
  {
    path: "/interest-reconciliation",
    requirement: CAN_RECONCILE_INTEREST,
    element: <ReconciliationPage />,
    navLabel: "Conciliación",
    card: {
      description: "Intereses devengados frente a acreditados, mes a mes.",
      actionLabel: "Conciliar",
    },
  },
];

function DuesSections({ shownRoles }: HomeContext) {
  return shownRoles.includes(ROLES.member) ? <MyDuesSection /> : null;
}

function ContributionsCards({ claims, shownRoles }: HomeContext) {
  return SCREENS.filter(
    ({ card, requirement }) =>
      card &&
      satisfies(claims, requirement) &&
      shownRoles.some((role) => requirement.roles?.includes(role)),
  ).map(({ path, navLabel = "", card }) => (
    <ActionCard
      key={path}
      title={navLabel}
      description={card?.description}
      actionLabel={card?.actionLabel ?? ""}
      actionComponent={RouterLink}
      actionTo={path}
    />
  ));
}

/** Dues, interest rates and their reconciliation (MS-04). */
export function createContributionsModule(apis: ContributionsApis): AppModule {
  return {
    id: "contributions",
    Provider: ({ children }) => (
      <ContributionsProvider apis={apis}>{children}</ContributionsProvider>
    ),
    routes: SCREENS.map(({ path, requirement, element }) => (
      <Route
        key={path}
        path={path}
        element={<RequireAuth requirement={requirement}>{element}</RequireAuth>}
      />
    )),
    HomeSections: DuesSections,
    HomeCards: ContributionsCards,
    navItems: (claims) =>
      SCREENS.flatMap(({ path, requirement, navLabel }) =>
        navLabel && satisfies(claims, requirement) ? [{ label: navLabel, to: path }] : [],
      ),
  };
}
