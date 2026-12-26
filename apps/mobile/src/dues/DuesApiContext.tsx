import type { ContributionsApi } from "@solidariaplus/contributions-api";
import { createContext, use } from "react";

export const DuesApiContext = createContext<ContributionsApi | undefined>(undefined);

export function useDuesApi(): ContributionsApi {
  const api = use(DuesApiContext);
  if (!api) throw new Error("useDuesApi must be used inside a DuesApiContext");
  return api;
}
