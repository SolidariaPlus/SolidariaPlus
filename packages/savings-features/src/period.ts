import { presetPeriods, type StatementPeriod } from "@solidariaplus/savings-api";

const DAY = /^\d{4}-\d{2}-\d{2}$/;

export { presetPeriods };

/** The period of the address bar, or the current month when it is missing or impossible. */
export function periodFrom(params: URLSearchParams): StatementPeriod {
  const from = params.get("from") ?? "";
  const to = params.get("to") ?? "";
  if (DAY.test(from) && DAY.test(to) && from <= to) return { from, to };
  const [current] = presetPeriods();
  return { from: current.from, to: current.to };
}
