import { formatCents } from "@solidariaplus/savings-api";
import { paysOut, type Receipt } from "@solidariaplus/teller-api";

/** The total as the member sees it: a withdrawal is negative, a reversal returns the money. */
export function signedTotal(receipt: Receipt): string {
  const total = formatCents(receipt.total);
  return paysOut(receipt) ? `−${total}` : total;
}
