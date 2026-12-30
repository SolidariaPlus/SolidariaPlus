import type { Purpose, Receipt, ReversalStatus, TransactionStatus } from "./models.js";

export const PURPOSE_LABELS: Readonly<Record<Purpose, string>> = {
  SAVINGS_DEPOSIT: "Depósito de ahorro",
  SAVINGS_WITHDRAWAL: "Retiro de ahorro",
  ORDINARY_CONTRIBUTION: "Cuota ordinaria",
  EXTRAORDINARY_CONTRIBUTION: "Cuota extraordinaria",
  LOAN_INSTALMENT: "Cuota de crédito",
  LOAN_PAYOFF: "Cancelación de crédito",
};

export const TRANSACTION_STATUS_LABELS: Readonly<Record<TransactionStatus, string>> = {
  PENDING: "En proceso",
  COMPLETED: "Completada",
  UNRESOLVED: "Sin resolver",
  FAILED: "Rechazada",
  REVERSED: "Reversada",
};

export const REVERSAL_STATUS_LABELS: Readonly<Record<ReversalStatus, string>> = {
  REQUESTED: "Reverso solicitado",
  AUTHORIZED: "Reverso autorizado",
  IN_PROGRESS: "Reverso en proceso",
  COMPLETED: "Reverso completado",
  FAILED: "Reverso fallido",
};

export function operationLabel({ kind, items }: Receipt): string {
  if (kind === "REVERSAL") return "Reverso";
  const has = (purpose: Purpose) => items.some((item) => item.purpose === purpose);
  if (has("SAVINGS_WITHDRAWAL")) return "Retiro";
  const deposit = has("SAVINGS_DEPOSIT");
  if (deposit && items.length === 1) return "Depósito";
  return deposit ? "Cobro y depósito" : "Cobro de cuotas";
}

/** A withdrawal leaves the account of the member; its reversal returns the money. */
export function paysOut({ kind, items }: Receipt): boolean {
  return kind !== "REVERSAL" && items.some((item) => item.purpose === "SAVINGS_WITHDRAWAL");
}

/** How long a withdrawal code lives (RF-08-03). */
export const WITHDRAWAL_CODE_SECONDS = 120;

/** Whole seconds left of a code, never more than its life: the clocks may differ. */
export function secondsUntil(expiresAt: Date | undefined, now: number): number {
  if (!expiresAt) return 0;
  const left = Math.ceil((expiresAt.getTime() - now) / 1000);
  return Math.min(WITHDRAWAL_CODE_SECONDS, Math.max(0, left));
}
