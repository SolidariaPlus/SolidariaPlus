import { describe, expect, it } from "vitest";
import { formatPercent, parseAmountToCents, percentToRate } from "./money.js";
import { isMinutesNumber, previousMonth, rateInForce } from "./presentation.js";

describe("money and rates", () => {
  it("converts percentages to fractions without floating point", () => {
    expect(percentToRate("3,65")).toBe("0.0365");
    expect(percentToRate("10")).toBe("0.1");
    expect(percentToRate("0.0001")).toBe("0.000001");
    expect(percentToRate("0")).toBe("0");
    expect(percentToRate("3.65001")).toBeUndefined();
    expect(percentToRate("-1")).toBeUndefined();
  });

  it("shows a fraction as a percentage", () => {
    expect(formatPercent("0.0365")).toBe("3,65 %");
    expect(formatPercent("0.1")).toBe("10 %");
    expect(formatPercent("0")).toBe("0 %");
  });

  it("trims a long run of zeros in linear time", () => {
    const rate = `0.${"0".repeat(100_000)}1`;

    expect(formatPercent(rate).endsWith("1 %")).toBe(true);
  }, 1_000);

  it("reads an amount in dollars as cents", () => {
    expect(parseAmountToCents("10")).toBe(1000);
    expect(parseAmountToCents("10,5")).toBe(1050);
    expect(parseAmountToCents("0.29")).toBe(29);
    expect(parseAmountToCents("0")).toBeUndefined();
    expect(parseAmountToCents("1,234")).toBeUndefined();
  });
});

describe("presentation rules", () => {
  it("picks the latest rate that already applies", () => {
    const rate = (effectiveFrom: string) => ({
      productCode: "SAVINGS",
      annualRate: "0.01",
      effectiveFrom,
      setAt: new Date(),
    });

    const current = rateInForce(
      [rate("2026-01-01"), rate("2026-07-01"), rate("2027-01-01")],
      "2026-12-26",
    );

    expect(current?.effectiveFrom).toBe("2026-07-01");
  });

  it("reconciles the last closed month", () => {
    expect(previousMonth("2027-01-10")).toBe("2026-12");
  });

  it("validates the number of the minutes", () => {
    expect(isMinutesNumber("ASM-2026/014")).toBe(true);
    expect(isMinutesNumber("ASM")).toBe(false);
    expect(isMinutesNumber("asm-1")).toBe(false);
  });
});
