import { describe, expect, it } from "vitest";
import {
  businessDate,
  formatCents,
  formatSignedCents,
  presetPeriods,
  runningBalances,
} from "./presentation.js";

const movement = (movementId: string, amount: number) => ({
  movementId,
  type: amount < 0 ? ("DEBIT" as const) : ("CREDIT" as const),
  recordedAt: new Date("2026-03-10T15:00:00Z"),
  amount,
  descriptionCode: undefined,
});

describe("presentation", () => {
  it("writes cents as money with an explicit sign for movements", () => {
    expect(formatCents(123456)).toContain("1.234,56");
    expect(formatSignedCents(-500)).toMatch(/^−.*5,00/);
    expect(formatSignedCents(500)).toMatch(/^\+.*5,00/);
  });

  it("uses the business day of Ecuador, not the UTC one", () => {
    expect(businessDate(new Date("2026-03-01T03:00:00Z"))).toBe("2026-02-28");
  });

  it("offers the usual periods across a year boundary", () => {
    expect(presetPeriods("2026-01-15").map(({ from, to }) => [from, to])).toEqual([
      ["2026-01-01", "2026-01-15"],
      ["2025-12-01", "2025-12-31"],
      ["2025-10-18", "2026-01-15"],
    ]);
  });

  it("carries the balance through the movements", () => {
    const rows = runningBalances({
      openingBalance: 1000,
      closingBalance: 1200,
      movements: [movement("a", 500), movement("b", -300)],
    });

    expect(rows.map(({ balance }) => balance)).toEqual([1500, 1200]);
  });
});
