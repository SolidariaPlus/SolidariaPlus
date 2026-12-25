import {
  SavingsApiError,
  type AccountStatement,
  type StatementPeriod,
} from "@solidariaplus/savings-api";
import { useCallback } from "react";
import { useRemote } from "../shared/useRemote";
import { useSavingsApi } from "./SavingsApiContext";

/** The account of the signed-in member. */
export function useAccount() {
  const api = useSavingsApi();
  const load = useCallback(() => api.getMyAccount(), [api]);
  return useRemote(load);
}

/** Statement of a period; waits until the account is known. */
export function useStatement(accountId: string | undefined, { from, to }: StatementPeriod) {
  const api = useSavingsApi();
  const load = useCallback(
    (): Promise<AccountStatement | undefined> =>
      accountId ? api.getStatement(accountId, { from, to }) : Promise.resolve(undefined),
    [api, accountId, from, to],
  );
  return useRemote(load);
}

/** A member who has not been admitted yet has no account: a normal state, not a failure. */
export function isMissingAccount(error: unknown): boolean {
  return error instanceof SavingsApiError && error.code === "ACCOUNT_NOT_FOUND";
}
