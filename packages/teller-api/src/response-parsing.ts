import { TellerApiError } from "./errors.js";
import {
  DUE_TYPES,
  PURPOSES,
  REVERSAL_STATUSES,
  TRANSACTION_KINDS,
  TRANSACTION_STATUSES,
  type OpenSession,
  type OutstandingDues,
  type Page,
  type Receipt,
  type Reversal,
  type SessionCashSummary,
  type TellerTransaction,
  type WithdrawalCode,
} from "./models.js";

type Json = Readonly<Record<string, unknown>>;

const invalid = () => new TellerApiError("invalid_response");

export function asRecord(value: unknown): Json {
  if (typeof value !== "object" || value === null) throw invalid();
  return value as Json;
}

export function text(value: unknown): string {
  if (typeof value !== "string") throw invalid();
  return value;
}

export function flag(value: unknown): boolean {
  if (typeof value !== "boolean") throw invalid();
  return value;
}

function integer(value: unknown): number {
  if (!Number.isInteger(value)) throw invalid();
  return value as number;
}

function optionalText(value: unknown): string | undefined {
  return value === null || value === undefined ? undefined : text(value);
}

function instant(value: unknown): Date {
  const date = new Date(text(value));
  if (Number.isNaN(date.getTime())) throw invalid();
  return date;
}

function oneOf<T extends string>(values: readonly T[], value: unknown): T {
  if (!values.includes(value as T)) throw invalid();
  return value as T;
}

function list<T>(value: unknown, item: (entry: Json) => T): T[] {
  if (!Array.isArray(value)) throw invalid();
  return value.map((entry) => item(asRecord(entry)));
}

export function parseReceipt(value: unknown): Receipt {
  const json = asRecord(value);
  return {
    transactionId: text(json["transactionId"]),
    folio: optionalText(json["folio"]),
    kind: oneOf(TRANSACTION_KINDS, json["kind"]),
    status: oneOf(TRANSACTION_STATUSES, json["status"]),
    total: integer(json["total"]),
    items: list(json["items"], (item) => ({
      purpose: oneOf(PURPOSES, item["purpose"]),
      amount: integer(item["amount"]),
    })),
    verificationCode: optionalText(json["verificationCode"]),
    recordedAt: instant(json["recordedAt"]),
  };
}

export function parseReversal(value: unknown): Reversal {
  const json = asRecord(value);
  return {
    reversalId: text(json["reversalId"]),
    transactionId: text(json["transactionId"]),
    status: oneOf(REVERSAL_STATUSES, json["status"]),
    reason: text(json["reason"]),
    failedStep: optionalText(json["failedStep"]),
    requestedAt: instant(json["requestedAt"]),
  };
}

function parseTransaction(json: Json): TellerTransaction {
  return {
    receipt: parseReceipt(json["receipt"]),
    sessionId: text(json["sessionId"]),
    memberReference: text(json["memberReference"]),
    reversal: json["reversal"] ? parseReversal(json["reversal"]) : undefined,
  };
}

function parsePage<T>(value: unknown, item: (entry: Json) => T): Page<T> {
  const json = asRecord(value);
  return {
    nodes: list(json["nodes"], item),
    endCursor: optionalText(json["endCursor"]),
    hasNextPage: flag(json["hasNextPage"]),
  };
}

export const parseTransactionPage = (value: unknown) => parsePage(value, parseTransaction);

export const parseTransactions = (value: unknown) => list(value, parseTransaction);

export const parseReceiptPage = (value: unknown) => parsePage(value, parseReceipt);

export function parseOpenSession(value: unknown): OpenSession {
  const json = asRecord(value);
  return {
    sessionId: text(json["sessionId"]),
    stationId: text(json["stationId"]),
    businessDate: text(json["businessDate"]),
    openedAt: instant(json["openedAt"]),
    openingCash: integer(json["openingCash"]),
    received: integer(json["received"]),
    paidOut: integer(json["paidOut"]),
    reversed: integer(json["reversed"]),
    cashOnHand: integer(json["cashOnHand"]),
    unresolved: integer(json["unresolved"]),
    singleOperationLimit: integer(json["singleOperationLimit"]),
  };
}

export function parseSummary(value: unknown): SessionCashSummary {
  const json = asRecord(value);
  return {
    sessionId: text(json["sessionId"]),
    received: integer(json["received"]),
    paidOut: integer(json["paidOut"]),
    reversed: integer(json["reversed"]),
    net: integer(json["net"]),
    transactions: integer(json["transactions"]),
    unresolved: integer(json["unresolved"]),
  };
}

export function parseDues(value: unknown): OutstandingDues {
  const json = asRecord(value);
  return {
    dues: list(json["dues"], (due) => ({
      dueId: text(due["dueId"]),
      dueType: oneOf(DUE_TYPES, due["dueType"]),
      period: text(due["period"]),
      dueDate: text(due["dueDate"]),
      outstanding: integer(due["outstanding"]),
    })),
    totalOutstanding: integer(json["totalOutstanding"]),
  };
}

export function parseWithdrawalCode(value: unknown): WithdrawalCode {
  const json = asRecord(value);
  return { code: text(json["code"]), expiresAt: instant(json["expiresAt"]) };
}
