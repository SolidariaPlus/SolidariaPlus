import type { AuthClaims } from "@solidariaplus/auth";
import type { ComponentType, ReactNode } from "react";

/** What a module needs to decide what it adds to a home page. */
export interface HomeContext {
  readonly claims: AuthClaims | undefined;
  /** Roles whose dashboard is shown: the one of the dashboard, or all the roles of the session. */
  readonly shownRoles: readonly string[];
  readonly dashboardRole: string | undefined;
}

/**
 * A domain of the application. A client lists the modules it ships in one place, so a release can
 * carry only the domains that are deployed.
 */
export interface AppModule {
  readonly id: string;
  /** Contexts (API clients) that the screens of the module read. */
  readonly Provider: ComponentType<{ readonly children: ReactNode }>;
  /** `<Route>` elements behind a session. */
  readonly routes: ReactNode;
  /** Blocks above the cards of the home page. */
  readonly HomeSections?: ComponentType<HomeContext>;
  /** Cards of the home page. */
  readonly HomeCards?: ComponentType<HomeContext>;
}

export function ModuleProviders({
  modules,
  children,
}: {
  readonly modules: readonly AppModule[];
  readonly children: ReactNode;
}) {
  return modules.reduceRight<ReactNode>(
    (inner, { id, Provider }) => <Provider key={id}>{inner}</Provider>,
    children,
  );
}
