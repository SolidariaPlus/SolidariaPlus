import type { ContributionsApi } from "@solidariaplus/contributions-api";
import type { MemberManagementApi } from "@solidariaplus/member-api";
import { createContext, useContext, type ReactNode } from "react";

export interface ContributionsApis {
  readonly contributionsApi: ContributionsApi;
  /** The member register, to find a member by their number. */
  readonly memberApi: MemberManagementApi;
}

const Context = createContext<ContributionsApis | undefined>(undefined);

export function ContributionsProvider({
  apis,
  children,
}: {
  readonly apis: ContributionsApis;
  readonly children: ReactNode;
}) {
  return <Context value={apis}>{children}</Context>;
}

export function useContributionsApis(): ContributionsApis {
  const apis = useContext(Context);
  if (!apis) throw new Error("useContributionsApis must be used inside ContributionsProvider");
  return apis;
}
