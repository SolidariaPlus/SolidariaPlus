import type { MemberManagementApi } from "@solidariaplus/member-api";
import { createContext, use } from "react";

export const MemberApiContext = createContext<MemberManagementApi | undefined>(undefined);

export function useMemberApi(): MemberManagementApi {
  const api = use(MemberApiContext);
  if (!api) throw new Error("useMemberApi must be used inside a MemberApiContext");
  return api;
}
