import {
  businessToday,
  formatDay,
  formatMonth,
  parseAmountToCents,
} from "@solidariaplus/contributions-api";
import type {
  OutstandingDue,
  OutstandingDues,
  Purpose,
  ReceiptItem,
} from "@solidariaplus/teller-api";

export interface Line {
  readonly key: string;
  readonly label: string;
  readonly detail: string;
  readonly overdue: boolean;
  readonly purpose: Purpose;
  readonly selected: boolean;
  /** As typed, in dollars. */
  readonly amount: string;
}

const typed = (cents: number) => (cents / 100).toFixed(2).replace(".", ",");

function dueLine(due: OutstandingDue, today: string): Line {
  const ordinary = due.dueType === "ORDINARY";
  const overdue = due.dueDate < today;
  return {
    key: due.dueId,
    label: ordinary
      ? `Cuota ordinaria de ${formatMonth(due.period)}`
      : `Cuota extraordinaria, acta ${due.period}`,
    detail: `${overdue ? "Venció" : "Vence"} el ${formatDay(due.dueDate)}`,
    overdue,
    purpose: ordinary ? "ORDINARY_CONTRIBUTION" : "EXTRAORDINARY_CONTRIBUTION",
    selected: true,
    amount: typed(due.outstanding),
  };
}

export function linesFrom({ dues }: OutstandingDues, today = businessToday()): Line[] {
  return dues.map((due) => dueLine(due, today));
}

const blankLine = (purpose: Purpose, label: string): Line => ({
  key: purpose,
  label,
  detail: "",
  overdue: false,
  purpose,
  selected: false,
  amount: "",
});

export const SAVINGS_LINE = blankLine("SAVINGS_DEPOSIT", "Sumar un depósito de ahorro");

/** To type the dues by hand when they cannot be read. */
export const MANUAL_LINES: readonly Line[] = [
  blankLine("ORDINARY_CONTRIBUTION", "Cuota ordinaria"),
  blankLine("EXTRAORDINARY_CONTRIBUTION", "Cuota extraordinaria"),
];

/** One item per purpose; undefined when nothing is checked or a checked amount is not valid. */
export function itemsOf(lines: readonly Line[]): ReceiptItem[] | undefined {
  const sums = new Map<Purpose, number>();
  for (const { purpose, amount, selected } of lines) {
    if (!selected) continue;
    const cents = parseAmountToCents(amount);
    if (cents === undefined) return undefined;
    sums.set(purpose, (sums.get(purpose) ?? 0) + cents);
  }
  if (sums.size === 0) return undefined;
  return [...sums].map(([purpose, amount]) => ({ purpose, amount }));
}

export function totalOf(items: readonly ReceiptItem[]): number {
  return items.reduce((total, item) => total + item.amount, 0);
}
