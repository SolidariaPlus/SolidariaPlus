import type { ArrearsStatus, Due, InterestRate } from "./models.js";

/** The only product that accrues interest (MS-04 configuration). */
export const SAVINGS_PRODUCT = "SAVINGS";

const TIME_ZONE = "America/Guayaquil";

const MONTH_NAME = new Intl.DateTimeFormat("es-EC", {
  month: "long",
  year: "numeric",
  timeZone: "UTC",
});

/** Today in America/Guayaquil, as YYYY-MM-DD. */
export function businessToday(now = new Date()): string {
  return new Intl.DateTimeFormat("en-CA", { timeZone: TIME_ZONE }).format(now);
}

/** The last closed month, which is the one that can be reconciled. */
export function previousMonth(today = businessToday()): string {
  const [year = 0, month = 1] = today.split("-").map(Number);
  return new Date(Date.UTC(year, month - 2, 1)).toISOString().slice(0, 7);
}

export function formatDay(day: string): string {
  return day.split("-").reverse().join("/");
}

/** "2026-12" is shown as "diciembre de 2026". */
export function formatMonth(month: string): string {
  return MONTH_NAME.format(new Date(`${month}-01T00:00:00Z`));
}

export function dueTitle(due: Due): string {
  return due.type === "ORDINARY"
    ? `Cuota de ${formatMonth(due.period)}`
    : `Cuota extraordinaria, acta ${due.minutesNumber ?? due.period}`;
}

export function isOverdue(due: Due, today = businessToday()): boolean {
  return due.dueDate < today;
}

/** RF-04-10: what the member owes late, with the amount written by the caller. */
export function arrearsSummary(
  { overdueDuesCount, overdueAmount, since }: ArrearsStatus,
  amount: (cents: number) => string,
): string {
  const count = overdueDuesCount === 1 ? "1 cuota vencida" : `${overdueDuesCount} cuotas vencidas`;
  const from = since ? `, en mora desde el ${formatDay(since)}` : "";
  return `${count} por ${amount(overdueAmount)}${from}.`;
}

/** The latest rate that already applies on the day. */
export function rateInForce(
  rates: readonly InterestRate[],
  today = businessToday(),
): InterestRate | undefined {
  return rates
    .filter((rate) => rate.effectiveFrom <= today)
    .sort((a, b) => b.effectiveFrom.localeCompare(a.effectiveFrom))[0];
}

/** Same rule as MS-04: capitals, digits, "-" and "/", with at least one digit. */
export function isMinutesNumber(value: string): boolean {
  return /^(?=.*\d)[A-Z0-9][A-Z0-9/-]{0,29}$/.test(value);
}
