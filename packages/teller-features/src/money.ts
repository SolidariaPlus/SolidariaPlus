import { formatCents } from "@solidariaplus/savings-api";
import type { Receipt } from "@solidariaplus/teller-api";

/** The total as the member sees it: a withdrawal is negative, a reversal returns the money. */
export function signedTotal({ kind, items, total }: Receipt): string {
  const paidOut =
    kind !== "REVERSAL" && items.some((item) => item.purpose === "SAVINGS_WITHDRAWAL");
  return paidOut ? `−${formatCents(total)}` : formatCents(total);
}
