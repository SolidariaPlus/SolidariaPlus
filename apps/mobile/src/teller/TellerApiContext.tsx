import type { TellerApi } from "@solidariaplus/teller-api";
import { createContext, use } from "react";

export const TellerApiContext = createContext<TellerApi | undefined>(undefined);

export function useTellerApi(): TellerApi {
  const api = use(TellerApiContext);
  if (!api) throw new Error("useTellerApi must be used inside a TellerApiContext");
  return api;
}
