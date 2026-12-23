import { SavingsApiError } from "./errors.js";
import {
  ACCOUNT_STATUSES,
  MOVEMENT_TYPES,
  type AccountStatement,
  type Movement,
  type SavingsAccount,
} from "./models.js";

type JsonRecord = Readonly<Record<string, unknown>>;

export function asRecord(value: unknown): JsonRecord {
  if (typeof value !== "object" || value === null || Array.isArray(value)) {
    throw invalid("an object was expected");
  }
  return value as JsonRecord;
}

function requireString(record: JsonRecord, key: string): string {
  const value = record[key];
  if (typeof value !== "string" || value.length === 0) throw invalid(`${key} is missing`);
  return value;
}

function requireCents(record: JsonRecord, key: string): number {
  const value = record[key];
  if (!Number.isSafeInteger(value)) throw invalid(`${key} is not an amount in cents`);
  return value as number;
}

function requireDate(record: JsonRecord, key: string): Date {
  const date = new Date(requireString(record, key));
  if (Number.isNaN(date.getTime())) throw invalid(`${key} is not a date`);
  return date;
}

function requireOneOf<T extends string>(value: unknown, allowed: readonly T[], key: string): T {
  if (!allowed.includes(value as T)) throw invalid(`${key} has an unknown value`);
  return value as T;
}

export function parseAccount(value: unknown): SavingsAccount {
  const record = asRecord(value);
  return {
    accountId: requireString(record, "accountId"),
    status: requireOneOf(record["status"], ACCOUNT_STATUSES, "status"),
    currencyCode: requireString(record, "currencyCode"),
    openedAt: requireDate(record, "openedAt"),
    balance: requireCents(record, "balance"),
    availableBalance: requireCents(record, "availableBalance"),
    heldBalance: requireCents(record, "heldBalance"),
  };
}

function parseMovement(value: unknown): Movement {
  const record = asRecord(value);
  const description = record["descriptionCode"];
  return {
    movementId: requireString(record, "movementId"),
    type: requireOneOf(record["type"], MOVEMENT_TYPES, "type"),
    recordedAt: requireDate(record, "recordedAt"),
    amount: requireCents(record, "amount"),
    descriptionCode: typeof description === "string" && description ? description : undefined,
  };
}

export function parseStatement(value: unknown): AccountStatement {
  const record = asRecord(value);
  const movements = record["movements"];
  if (!Array.isArray(movements)) throw invalid("movements is not a list");
  return {
    openingBalance: requireCents(record, "openingBalance"),
    closingBalance: requireCents(record, "closingBalance"),
    movements: movements.map(parseMovement),
  };
}

export function invalid(detail: string): SavingsApiError {
  return new SavingsApiError("invalid_response", detail);
}
