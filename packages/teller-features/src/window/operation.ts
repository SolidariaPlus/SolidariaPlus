import { formatCents } from "@solidariaplus/savings-api";
import type { CashInput, ReceiptItem, TellerApi, WithdrawalInput } from "@solidariaplus/teller-api";
import { totalOf } from "./collection";

/** A money movement ready to be sent: its key makes a repeated send harmless. */
export type Operation =
  | { readonly kind: "deposit" | "collection"; readonly input: CashInput }
  | { readonly kind: "withdrawal"; readonly input: WithdrawalInput };

/** An operation before it gets its idempotency key. */
export type Draft =
  | { readonly kind: "deposit" | "collection"; readonly input: Omit<CashInput, "idempotencyKey"> }
  | { readonly kind: "withdrawal"; readonly input: Omit<WithdrawalInput, "idempotencyKey"> };

export type OperationKind = Operation["kind"];

export const withKey = (draft: Draft): Operation =>
  ({ ...draft, input: { ...draft.input, idempotencyKey: crypto.randomUUID() } }) as Operation;

export function sendOperation(api: TellerApi, operation: Operation) {
  switch (operation.kind) {
    case "deposit":
      return api.recordDeposit(operation.input);
    case "collection":
      return api.recordCollection(operation.input);
    case "withdrawal":
      return api.recordWithdrawal(operation.input);
  }
}

export function operationItems(operation: Operation): readonly ReceiptItem[] {
  return operation.kind === "withdrawal"
    ? [{ purpose: "SAVINGS_WITHDRAWAL", amount: operation.input.amount }]
    : operation.input.items;
}

export function operationTotal(operation: Operation): string {
  return formatCents(totalOf(operationItems(operation)));
}

/** A withdrawal restored from storage has lost its code, which is never written. */
export function canSend(operation: Operation): boolean {
  if (operation.kind !== "withdrawal") return true;
  const { withdrawalCode, attestation } = operation.input;
  return Boolean(withdrawalCode ?? attestation);
}
