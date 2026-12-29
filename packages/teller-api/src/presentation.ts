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
