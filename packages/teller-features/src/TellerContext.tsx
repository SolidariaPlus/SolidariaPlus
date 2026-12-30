import type { MemberManagementApi } from "@solidariaplus/member-api";
import type { SavingsApi } from "@solidariaplus/savings-api";
import type { TellerApi } from "@solidariaplus/teller-api";
import { createContext, useContext, type ReactNode } from "react";

export interface TellerApis {
  readonly tellerApi: TellerApi;
  /** The member register, to find a member by their number. */
  readonly memberApi: MemberManagementApi;
  readonly savingsApi: SavingsApi;
}

const Context = createContext<TellerApis | undefined>(undefined);

export function TellerProvider({
  apis,
  children,
}: {
  readonly apis: TellerApis;
  readonly children: ReactNode;
}) {
  return <Context value={apis}>{children}</Context>;
}

export function useTellerApis(): TellerApis {
  const apis = useContext(Context);
  if (!apis) throw new Error("useTellerApis must be used inside TellerProvider");
  return apis;
}
