import type { MemberManagementApi } from "@solidariaplus/member-api";
import type { SavingsApi } from "@solidariaplus/savings-api";
import { createContext, useContext, type ReactNode } from "react";

export interface SavingsApis {
  readonly savingsApi: SavingsApi;
  /** The member register, to find a member and read their right to transact. */
  readonly memberApi: MemberManagementApi;
}

const Context = createContext<SavingsApis | undefined>(undefined);

export function SavingsProvider({
  apis,
  children,
}: {
  readonly apis: SavingsApis;
  readonly children: ReactNode;
}) {
  return <Context value={apis}>{children}</Context>;
}

export function useSavingsApis(): SavingsApis {
  const apis = useContext(Context);
  if (!apis) throw new Error("useSavingsApis must be used inside SavingsProvider");
  return apis;
}
