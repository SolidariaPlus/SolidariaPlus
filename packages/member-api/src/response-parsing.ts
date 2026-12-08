import { MemberApiError } from "./errors.js";
import {
  BOND_TYPES,
  MEMBER_STATUSES,
  RESTRICTIONS,
  type Eligibility,
  type Member,
} from "./models.js";

export type JsonRecord = Readonly<Record<string, unknown>>;

export function asRecord(value: unknown): JsonRecord {
  if (typeof value !== "object" || value === null || Array.isArray(value)) {
    throw invalid("an object was expected");
  }
  return value as JsonRecord;
}

export function asList(value: unknown): readonly unknown[] {
  if (!Array.isArray(value)) throw invalid("a list was expected");
  return value;
}

export function requireString(record: JsonRecord, key: string): string {
  const value = record[key];
  if (typeof value !== "string" || value.length === 0) throw invalid(`${key} is missing`);
  return value;
}

export function requireNumber(record: JsonRecord, key: string): number {
  const value = record[key];
  if (typeof value !== "number" || !Number.isFinite(value)) throw invalid(`${key} is not a number`);
  return value;
}

export function requireBoolean(record: JsonRecord, key: string): boolean {
  const value = record[key];
  if (typeof value !== "boolean") throw invalid(`${key} is not a boolean`);
  return value;
}

export function requireDate(record: JsonRecord, key: string): Date {
  const date = new Date(requireString(record, key));
  if (Number.isNaN(date.getTime())) throw invalid(`${key} is not a date`);
  return date;
}

function requireOneOf<T extends string>(value: unknown, allowed: readonly T[], key: string): T {
  if (!allowed.includes(value as T)) throw invalid(`${key} has an unknown value`);
  return value as T;
}

export function parseMember(value: unknown): Member {
  const record = asRecord(value);
  const { admissionDate, certificateNumber } = record;
  return {
    memberId: requireString(record, "memberId"),
    memberNumber: requireString(record, "memberNumber"),
    bondType: requireOneOf(record["bondType"], BOND_TYPES, "bondType"),
    status: requireOneOf(record["status"], MEMBER_STATUSES, "status"),
    admissionDate: typeof admissionDate === "string" ? admissionDate : undefined,
    certificateNumber: typeof certificateNumber === "number" ? certificateNumber : undefined,
    registeredAt: requireDate(record, "registeredAt"),
    eligibility: parseEligibility(record["eligibility"]),
  };
}

function parseEligibility(value: unknown): Eligibility {
  const record = asRecord(value);
  return {
    canTransact: requireBoolean(record, "canTransact"),
    canApplyForCredit: requireBoolean(record, "canApplyForCredit"),
    canVote: requireBoolean(record, "canVote"),
    restrictions: asList(record["restrictions"]).map((entry) =>
      requireOneOf(entry, RESTRICTIONS, "restrictions"),
    ),
    effectiveAt: requireDate(record, "effectiveAt"),
  };
}

function invalid(detail: string): MemberApiError {
  return new MemberApiError("invalid_response", `Invalid member-management response: ${detail}`);
}
