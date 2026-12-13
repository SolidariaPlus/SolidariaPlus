import { createHash, randomBytes } from "node:crypto";

export const CONTENT_TYPE = "application/cloudevents+json";
export const KYC_DOCUMENT_TYPES = new Set([
  "IDENTITY_CARD_FRONT",
  "IDENTITY_CARD_BACK",
  "PORTRAIT",
  "BOND_EVIDENCE",
]);

export function isUuidV7(value) {
  return (
    typeof value === "string" &&
    /^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(value)
  );
}

export function uuidV7From(timestamp, uniquenessKey) {
  const milliseconds = Date.parse(timestamp);
  if (!Number.isFinite(milliseconds) || milliseconds < 0 || milliseconds > 0xffffffffffff) {
    throw new Error("Invalid S3 event timestamp");
  }

  const digest = createHash("sha256").update(uniquenessKey).digest();
  const bytes = Buffer.from(digest.subarray(0, 16));
  const time = BigInt(milliseconds);
  for (let index = 5; index >= 0; index -= 1) {
    bytes[index] = Number((time >> BigInt((5 - index) * 8)) & 0xffn);
  }
  bytes[6] = 0x70 | (bytes[6] & 0x0f);
  bytes[8] = 0x80 | (bytes[8] & 0x3f);

  const hex = bytes.toString("hex");
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

export function randomUuidV7(now = Date.now()) {
  const bytes = randomBytes(16);
  const time = BigInt(now);
  for (let index = 5; index >= 0; index -= 1) {
    bytes[index] = Number((time >> BigInt((5 - index) * 8)) & 0xffn);
  }
  bytes[6] = 0x70 | (bytes[6] & 0x0f);
  bytes[8] = 0x80 | (bytes[8] & 0x3f);
  const hex = bytes.toString("hex");
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}
