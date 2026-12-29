import { useCallback, useSyncExternalStore } from "react";

/** Seconds left until {@code expiresAt}, never more than {@code totalSeconds}. */
export function useCountdown(expiresAt: Date | undefined, totalSeconds = 120): number {
  const subscribe = useCallback(
    (tick: () => void) => {
      if (!expiresAt) return () => {};
      const timer = setInterval(tick, 500);
      return () => clearInterval(timer);
    },
    [expiresAt],
  );
  return useSyncExternalStore(subscribe, () => {
    if (!expiresAt) return 0;
    const left = Math.ceil((expiresAt.getTime() - Date.now()) / 1000);
    return Math.min(totalSeconds, Math.max(0, left));
  });
}
