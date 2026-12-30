import { paysOut, type Receipt } from "@solidariaplus/teller-api";
import { useBalanceVisibility } from "../savings/BalanceVisibility";

/** The total as the member sees it, hidden with the rest of their amounts. */
export function useReceiptAmount() {
  const { amount, signed } = useBalanceVisibility();
  return (receipt: Receipt) => (paysOut(receipt) ? signed(-receipt.total) : amount(receipt.total));
}
