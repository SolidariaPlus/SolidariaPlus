import { useCallback } from "react";
import { useRemote } from "../shared/useRemote";
import { useDuesApi } from "./DuesApiContext";

/** Unpaid dues of the signed-in member (MS-04), oldest first. */
export function useMyDues() {
  const api = useDuesApi();
  const load = useCallback(() => api.getMyDues(), [api]);
  return useRemote(load);
}
