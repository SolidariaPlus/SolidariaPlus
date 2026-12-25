import type { SavingsApi } from "@solidariaplus/savings-api";
import { createContext, use } from "react";

export const SavingsApiContext = createContext<SavingsApi | undefined>(undefined);

export function useSavingsApi(): SavingsApi {
  const api = use(SavingsApiContext);
  if (!api) throw new Error("useSavingsApi must be used inside a SavingsApiContext");
  return api;
}
