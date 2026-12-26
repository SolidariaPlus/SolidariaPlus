import { ContributionsApiError } from "./errors.js";
import {
  DUE_TYPES,
  type Due,
  type DueType,
  type ExtraordinaryDueResult,
  type InterestRate,
  type InterestReconciliation,
  type MemberDues,
} from "./models.js";
import { trimTrailingZeros } from "./money.js";

type JsonRecord = Readonly<Record<string, unknown>>;

function invalid(detail: string): ContributionsApiError {
  return new ContributionsApiError("invalid_response", detail);
}

export function asRecord(value: unknown): JsonRecord {
  if (typeof value !== "object" || value === null || Array.isArray(value)) {
    throw invalid("an object was expected");
  }
  return value as JsonRecord;
}

function asList(value: unknown): readonly unknown[] {
  if (!Array.isArray(value)) throw invalid("a list was expected");
  return value;
}

function requireString(record: JsonRecord, key: string): string {
  const value = record[key];
  if (typeof value !== "string" || value.length === 0) throw invalid(`${key} is missing`);
  return value;
}

function optionalString(record: JsonRecord, key: string): string | undefined {
  const value = record[key];
  return typeof value === "string" && value ? value : undefined;
}

function requireInteger(record: JsonRecord, key: string): number {
  const value = record[key];
  if (!Number.isSafeInteger(value)) throw invalid(`${key} is not an integer`);
  return value as number;
}

function requireBoolean(record: JsonRecord, key: string): boolean {
  const value = record[key];
  if (typeof value !== "boolean") throw invalid(`${key} is not a boolean`);
  return value;
}

/** The Decimal scalar may travel as a JSON string or number. */
function requireDecimal(record: JsonRecord, key: string): string {
  const value = record[key];
  const text = typeof value === "number" ? value.toFixed(10) : value;
  if (typeof text !== "string" || !/^-?\d+(\.\d+)?$/.test(text)) {
    throw invalid(`${key} is not a decimal`);
  }
  if (!text.includes(".")) return text;
  const trimmed = trimTrailingZeros(text);
  return trimmed.endsWith(".") ? trimmed.slice(0, -1) : trimmed;
}

function parseDue(value: unknown): Due {
  const record = asRecord(value);
  const type = record["dueType"];
  if (!DUE_TYPES.includes(type as DueType)) throw invalid("dueType has an unknown value");
  return {
    dueId: requireString(record, "dueId"),
    type: type as DueType,
    period: requireString(record, "period"),
    dueDate: requireString(record, "dueDate"),
    amount: requireInteger(record, "amount"),
    outstanding: requireInteger(record, "outstanding"),
    minutesNumber: optionalString(record, "minutesNumber"),
    minutesDate: optionalString(record, "minutesDate"),
  };
}

export function parseMemberDues(value: unknown): MemberDues {
  const record = asRecord(value);
  const arrears = asRecord(record["arrears"]);
  return {
    dues: asList(record["dues"]).map(parseDue),
    totalOutstanding: requireInteger(record, "totalOutstanding"),
    arrears: {
      inArrears: requireBoolean(arrears, "inArrears"),
      overdueDuesCount: requireInteger(arrears, "overdueDuesCount"),
      overdueAmount: requireInteger(arrears, "overdueAmount"),
      since: optionalString(arrears, "since"),
    },
  };
}

export function parseRate(value: unknown): InterestRate {
  const record = asRecord(value);
  const setAt = new Date(requireString(record, "setAt"));
  if (Number.isNaN(setAt.getTime())) throw invalid("setAt is not a date");
  return {
    productCode: requireString(record, "productCode"),
    annualRate: requireDecimal(record, "annualRate"),
    effectiveFrom: requireString(record, "effectiveFrom"),
    setAt,
  };
}

export function parseRates(value: unknown): InterestRate[] {
  return asList(value).map(parseRate);
}

export function parseReconciliation(value: unknown): InterestReconciliation {
  const record = asRecord(value);
  return {
    periodMonth: requireString(record, "periodMonth"),
    accrued: requireDecimal(record, "accrued"),
    credited: requireInteger(record, "credited"),
    difference: requireDecimal(record, "difference"),
    tolerance: requireDecimal(record, "tolerance"),
    withinTolerance: requireBoolean(record, "withinTolerance"),
  };
}

export function parseIssueResult(value: unknown): ExtraordinaryDueResult {
  const record = asRecord(value);
  return {
    issuedCount: requireInteger(record, "issuedCount"),
    alreadyIssuedCount: requireInteger(record, "alreadyIssuedCount"),
  };
}
