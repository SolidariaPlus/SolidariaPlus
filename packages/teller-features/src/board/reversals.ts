import type {
  ReversalStatus,
  TellerApi,
  TellerTransaction,
  TransactionFilter,
} from "@solidariaplus/teller-api";

export const REVERSAL_TABS: readonly (readonly [string, readonly ReversalStatus[]])[] = [
  ["Por autorizar", ["REQUESTED"]],
  ["En proceso", ["AUTHORIZED", "IN_PROGRESS"]],
  ["Completados", ["COMPLETED"]],
  ["Fallidos", ["FAILED"]],
];

export async function listAll(
  api: TellerApi,
  filter: TransactionFilter,
): Promise<readonly TellerTransaction[]> {
  const rows: TellerTransaction[] = [];
  let after: string | undefined;
  do {
    const page = await api.listTransactions(filter, after);
    rows.push(...page.nodes);
    after = page.hasNextPage ? page.endCursor : undefined;
  } while (after);
  return rows;
}

export function previousDay(date: string): string {
  const day = new Date(`${date}T00:00:00Z`);
  day.setUTCDate(day.getUTCDate() - 1);
  return day.toISOString().slice(0, 10);
}
