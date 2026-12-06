import type { MemberManagementApi } from "@solidariaplus/member-api";
import { createContext, use, type ReactNode } from "react";

const MemberApiContext = createContext<MemberManagementApi | undefined>(undefined);

export function MemberApiProvider({
  api,
  children,
}: {
  readonly api: MemberManagementApi;
  readonly children: ReactNode;
}) {
  return <MemberApiContext value={api}>{children}</MemberApiContext>;
}

export function useMemberApi(): MemberManagementApi {
  const api = use(MemberApiContext);
  if (!api) throw new Error("useMemberApi must be used inside a MemberApiProvider");
  return api;
}
