import { formatCents, formatSignedCents } from "@solidariaplus/savings-api";
import { createContext, use, useEffect, useMemo, useState, type ReactNode } from "react";
import type { SecureValue } from "../auth/secure-store";

const MASK = "$ ••••";
const SPOKEN_MASK = "monto oculto";

export interface Amount {
  /** What the screen shows. */
  readonly text: string;
  /** What TalkBack says. */
  readonly spoken: string;
}

interface BalanceVisibility {
  readonly hidden: boolean;
  readonly toggle: () => void;
  readonly amount: (cents: number, currencyCode?: string) => Amount;
  readonly signed: (cents: number, currencyCode?: string) => Amount;
}

const Context = createContext<BalanceVisibility | undefined>(undefined);

export function BalanceVisibilityProvider({
  store,
  children,
}: {
  readonly store: SecureValue;
  readonly children: ReactNode;
}) {
  const [stored, setStored] = useState<boolean>();

  useEffect(() => {
    let active = true;
    store.read().then(
      (value) => active && setStored((current) => current ?? value === "true"),
      () => active && setStored((current) => current ?? false),
    );
    return () => {
      active = false;
    };
  }, [store]);

  // Hidden until the preference is known, so a hidden balance never flashes.
  const hidden = stored ?? true;

  const value = useMemo<BalanceVisibility>(() => {
    const show = (text: string): Amount =>
      hidden ? { text: MASK, spoken: SPOKEN_MASK } : { text, spoken: text };
    return {
      hidden,
      toggle: () => {
        setStored(!hidden);
        // Failing to remember the choice only means asking again next time.
        store.write(String(!hidden)).catch(() => undefined);
      },
      amount: (cents, currencyCode) => show(formatCents(cents, currencyCode)),
      signed: (cents, currencyCode) => show(formatSignedCents(cents, currencyCode)),
    };
  }, [hidden, store]);

  return <Context value={value}>{children}</Context>;
}

export function useBalanceVisibility(): BalanceVisibility {
  const value = use(Context);
  if (!value) throw new Error("useBalanceVisibility must be used inside its provider");
  return value;
}
