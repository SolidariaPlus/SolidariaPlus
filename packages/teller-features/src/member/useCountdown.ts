import { secondsUntil } from "@solidariaplus/teller-api";
import { useCallback, useSyncExternalStore } from "react";

/** Seconds left of a withdrawal code, updated while the page is open. */
export function useCountdown(expiresAt: Date | undefined): number {
  const subscribe = useCallback(
    (tick: () => void) => {
      if (!expiresAt) return () => {};
      const timer = setInterval(tick, 500);
      return () => clearInterval(timer);
    },
    [expiresAt],
  );
  return useSyncExternalStore(subscribe, () => secondsUntil(expiresAt, Date.now()));
}
