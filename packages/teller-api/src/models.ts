export const PURPOSES = [
  "SAVINGS_DEPOSIT",
  "SAVINGS_WITHDRAWAL",
  "ORDINARY_CONTRIBUTION",
  "EXTRAORDINARY_CONTRIBUTION",
  "LOAN_INSTALMENT",
  "LOAN_PAYOFF",
] as const;
export const TRANSACTION_KINDS = ["OPERATION", "REVERSAL"] as const;
export const TRANSACTION_STATUSES = [
  "PENDING",
  "COMPLETED",
  "UNRESOLVED",
  "FAILED",
  "REVERSED",
] as const;
export const REVERSAL_STATUSES = [
  "REQUESTED",
  "AUTHORIZED",
  "IN_PROGRESS",
  "COMPLETED",
  "FAILED",
] as const;
export const DUE_TYPES = ["ORDINARY", "EXTRAORDINARY"] as const;

export type Purpose = (typeof PURPOSES)[number];
export type TransactionKind = (typeof TRANSACTION_KINDS)[number];
export type TransactionStatus = (typeof TRANSACTION_STATUSES)[number];
export type ReversalStatus = (typeof REVERSAL_STATUSES)[number];
export type DueType = (typeof DUE_TYPES)[number];

export interface ReceiptItem {
  readonly purpose: Purpose;
  /** Integer cents, as every amount of MS-08. */
  readonly amount: number;
}

export interface Receipt {
  readonly transactionId: string;
  readonly folio: string | undefined;
  readonly kind: TransactionKind;
  readonly status: TransactionStatus;
  readonly total: number;
  readonly items: readonly ReceiptItem[];
  readonly verificationCode: string | undefined;
  readonly recordedAt: Date;
}

export interface Reversal {
  readonly reversalId: string;
  readonly transactionId: string;
  readonly status: ReversalStatus;
  readonly reason: string;
  readonly failedStep: string | undefined;
  readonly requestedAt: Date;
}

export interface TellerTransaction {
  readonly receipt: Receipt;
  readonly sessionId: string;
  readonly memberReference: string;
  readonly reversal: Reversal | undefined;
}

export interface Page<T> {
  readonly nodes: readonly T[];
  readonly endCursor: string | undefined;
  readonly hasNextPage: boolean;
}

export interface OpenSession {
  readonly sessionId: string;
  readonly stationId: string;
  /** Business date (YYYY-MM-DD) in America/Guayaquil. */
  readonly businessDate: string;
  readonly openedAt: Date;
  readonly openingCash: number;
  readonly received: number;
  readonly paidOut: number;
  readonly reversed: number;
  readonly cashOnHand: number;
  readonly unresolved: number;
  readonly singleOperationLimit: number;
}

export interface SessionCashSummary {
  readonly sessionId: string;
  readonly received: number;
  readonly paidOut: number;
  readonly reversed: number;
  readonly net: number;
  readonly transactions: number;
  readonly unresolved: number;
}

export interface OutstandingDue {
  readonly dueId: string;
  readonly dueType: DueType;
  readonly period: string;
  readonly dueDate: string;
  readonly outstanding: number;
}

export interface OutstandingDues {
  readonly dues: readonly OutstandingDue[];
  readonly totalOutstanding: number;
}

export interface WithdrawalCode {
  readonly code: string;
  readonly expiresAt: Date;
}

export interface CashInput {
  readonly idempotencyKey: string;
  readonly memberId: string;
  readonly cashReceived: number;
  readonly items: readonly ReceiptItem[];
}

export interface WithdrawalInput {
  readonly idempotencyKey: string;
  readonly memberId: string;
  readonly amount: number;
  readonly withdrawalCode?: string;
  readonly attestation?: string;
}

export interface TransactionFilter {
  readonly sessionId?: string;
  readonly businessDate?: string;
  readonly reversalStatus?: ReversalStatus;
}
