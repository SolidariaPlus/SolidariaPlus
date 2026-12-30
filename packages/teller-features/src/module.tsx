import {
  RequireAuth,
  satisfies,
  type AccessRequirement,
  ROLES,
  type AppModule,
  type HomeContext,
} from "@solidariaplus/app-features";
import { ActionCard } from "@solidariaplus/ui";
import type { ReactElement } from "react";
import { Link as RouterLink, Route } from "react-router";
import {
  CAN_AUTHORIZE_REVERSALS,
  CAN_OPERATE_TILL,
  CAN_REVIEW_OPERATIONS,
  CAN_VIEW_OWN_RECEIPTS,
} from "./access";
import { ReversalsPage } from "./board/ReversalsPage";
import { LastReceiptSection } from "./HomeSections";
import { MyReceiptsPage } from "./member/MyReceiptsPage";
import { WithdrawPage } from "./member/WithdrawPage";
import { CashWindowPage } from "./window/CashWindowPage";
import { OperationsPage } from "./operations/OperationsPage";
import { ReceiptLookupPage } from "./operations/ReceiptLookupPage";
import { TellerProvider, type TellerApis } from "./TellerContext";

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
    path: "/cash-window",
    requirement: CAN_OPERATE_TILL,
    element: <CashWindowPage />,
    navLabel: "Ventanilla",
    card: {
      description: "Depósitos, cobro de cuotas y retiros en tu caja.",
      actionLabel: "Abrir ventanilla",
    },
  },
  {
    path: "/reversals",
    requirement: CAN_AUTHORIZE_REVERSALS,
    element: <ReversalsPage />,
    navLabel: "Reversos",
    card: {
      description: "Reversos pedidos en ventanilla que esperan tu autorización.",
      actionLabel: "Ver reversos",
    },
  },
  {
    path: "/operations",
    requirement: CAN_REVIEW_OPERATIONS,
    element: <OperationsPage />,
    navLabel: "Operaciones",
  },
  {
    path: "/receipts",
    requirement: CAN_OPERATE_TILL,
    element: <ReceiptLookupPage />,
    navLabel: "Comprobantes",
  },
  {
    path: "/withdraw",
    requirement: CAN_VIEW_OWN_RECEIPTS,
    element: <WithdrawPage />,
    navLabel: "Retirar",
  },
  {
    path: "/my-receipts",
    requirement: CAN_VIEW_OWN_RECEIPTS,
    element: <MyReceiptsPage />,
    navLabel: "Comprobantes",
  },
];

function TellerSections({ shownRoles }: HomeContext) {
  return shownRoles.includes(ROLES.member) ? <LastReceiptSection /> : null;
}

function TellerCards({ claims, shownRoles }: HomeContext) {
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

/** Cash operations at the till and their receipts (MS-08). */
export function createTellerModule(apis: TellerApis): AppModule {
  return {
    id: "teller",
    Provider: ({ children }) => <TellerProvider apis={apis}>{children}</TellerProvider>,
    routes: SCREENS.map(({ path, requirement, element }) => (
      <Route
        key={path}
        path={path}
        element={<RequireAuth requirement={requirement}>{element}</RequireAuth>}
      />
    )),
    HomeSections: TellerSections,
    HomeCards: TellerCards,
    navItems: (claims) =>
      SCREENS.flatMap(({ path, requirement, navLabel }) =>
        navLabel && satisfies(claims, requirement) ? [{ label: navLabel, to: path }] : [],
      ),
  };
}
