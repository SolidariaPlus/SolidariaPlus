import type { AuthClaims } from "@solidariaplus/auth";
import { createContext, type ComponentType, type ReactNode } from "react";

/** What a module needs to decide what it adds to a home page. */
export interface HomeContext {
  readonly claims: AuthClaims | undefined;
  /** Roles whose dashboard is shown: the one of the dashboard, or all the roles of the session. */
  readonly shownRoles: readonly string[];
  readonly dashboardRole: string | undefined;
}

export interface NavItem {
  readonly label: string;
  readonly to: string;
}

/** The modules of the client, for the navigation bar of the shell. */
export const ModulesContext = createContext<readonly AppModule[]>([]);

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
  /** Entries of the navigation bar for the signed-in user. */
  readonly navItems?: (claims: AuthClaims | undefined) => readonly NavItem[];
}

export function ModuleProviders({
  modules,
  children,
}: {
  readonly modules: readonly AppModule[];
  readonly children: ReactNode;
}) {
  return (
    <ModulesContext value={modules}>
      {modules.reduceRight<ReactNode>(
        (inner, { id, Provider }) => (
          <Provider key={id}>{inner}</Provider>
        ),
        children,
      )}
    </ModulesContext>
  );
}
