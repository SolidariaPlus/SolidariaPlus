import type {
  AccountStatement,
  AccountStatus,
  Movement,
  MovementType,
  StatementPeriod,
} from "./models.js";

/** Presentation rules shared by the web and mobile clients of MS-03. */

const TIME_ZONE = "America/Guayaquil";

/** RN-02-15: every screen that shows money says that it is not insured. */
export const NOT_INSURED_NOTICE =
  "Los depósitos en esta caja no están cubiertos por el seguro de depósitos.";

export const ACCOUNT_STATUS_LABELS: Readonly<Record<AccountStatus, string>> = {
  PENDING: "Pendiente de activación",
  ACTIVE: "Activa",
  FROZEN: "Congelada",
  CLOSED: "Cerrada",
};

export const MOVEMENT_TYPE_LABELS: Readonly<Record<MovementType, string>> = {
  CREDIT: "Depósito o abono",
  DEBIT: "Retiro o débito",
  INTEREST: "Interés acreditado",
};

export function formatCents(cents: number, currencyCode = "USD"): string {
  return new Intl.NumberFormat("es-EC", { style: "currency", currency: currencyCode }).format(
    cents / 100,
  );
}

/** A movement amount with its sign always written, so it does not depend on colour. */
export function formatSignedCents(cents: number, currencyCode = "USD"): string {
  return `${cents < 0 ? "−" : "+"}${formatCents(Math.abs(cents), currencyCode)}`;
}

/** Business date (YYYY-MM-DD) in America/Guayaquil. */
export function businessDate(date: Date): string {
  return new Intl.DateTimeFormat("en-CA", { timeZone: TIME_ZONE }).format(date);
}

/** Calendar arithmetic on business dates, done in UTC so no time zone can move a day. */
function shift(date: string, { months = 0, days = 0 }, dayOfMonth?: number): string {
  const [year = 0, month = 1, day = 1] = date.split("-").map(Number);
  return new Date(Date.UTC(year, month - 1 + months, (dayOfMonth ?? day) + days))
    .toISOString()
    .slice(0, 10);
}

export interface PeriodPreset extends StatementPeriod {
  readonly label: string;
}

/** Current month, previous month and the last 90 days, in that order. */
export function presetPeriods(
  today = businessDate(new Date()),
): [PeriodPreset, PeriodPreset, PeriodPreset] {
  return [
    { label: "Este mes", from: shift(today, {}, 1), to: today },
    { label: "Mes anterior", from: shift(today, { months: -1 }, 1), to: shift(today, {}, 0) },
    { label: "Últimos 90 días", from: shift(today, { days: -89 }), to: today },
  ];
}

export interface StatementRow {
  readonly movement: Movement;
  /** Balance of the account right after this movement. */
  readonly balance: number;
}

/** Movements in the order MS-03 returns them, each with the balance it left. */
export function runningBalances(statement: AccountStatement): StatementRow[] {
  let balance = statement.openingBalance;
  return statement.movements.map((movement) => {
    balance += movement.amount;
    return { movement, balance };
  });
}
