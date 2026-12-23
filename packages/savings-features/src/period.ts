import { businessDate } from "@solidariaplus/app-features";
import type { StatementPeriod } from "@solidariaplus/savings-api";

const DAY = /^\d{4}-\d{2}-\d{2}$/;

/** Calendar arithmetic on business dates, done in UTC so no time zone can move a day. */
function shift(date: string, { months = 0, days = 0 }, dayOfMonth?: number): string {
  const [year = 0, month = 1, day = 1] = date.split("-").map(Number);
  return new Date(Date.UTC(year, month - 1 + months, (dayOfMonth ?? day) + days))
    .toISOString()
    .slice(0, 10);
}

export function presetPeriods(today = businessDate(new Date())) {
  return [
    { label: "Este mes", from: shift(today, {}, 1), to: today },
    { label: "Mes anterior", from: shift(today, { months: -1 }, 1), to: shift(today, {}, 0) },
    { label: "Últimos 90 días", from: shift(today, { days: -89 }), to: today },
  ];
}

/** The period of the address bar, or the current month when it is missing or impossible. */
export function periodFrom(params: URLSearchParams): StatementPeriod {
  const from = params.get("from") ?? "";
  const to = params.get("to") ?? "";
  if (DAY.test(from) && DAY.test(to) && from <= to) return { from, to };
  const [current] = presetPeriods();
  return { from: current?.from ?? "", to: current?.to ?? "" };
}
