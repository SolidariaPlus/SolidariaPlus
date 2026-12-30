import { secondsUntil } from "@solidariaplus/teller-api";
import { useEffect, useState } from "react";

/** Seconds left of a withdrawal code, updated while it is on screen. */
export function useCountdown(expiresAt: Date): number {
  const [now, setNow] = useState(Date.now);
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 500);
    return () => clearInterval(timer);
  }, []);
  return secondsUntil(expiresAt, now);
}
