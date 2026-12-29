import { describe, expect, it } from "vitest";
import { itemsOf, linesFrom, totalOf, type Line } from "./collection";

const line = (amount: string, overrides: Partial<Line> = {}): Line => ({
  key: amount,
  label: "Cuota ordinaria",
  detail: "",
  overdue: false,
  purpose: "ORDINARY_CONTRIBUTION",
  selected: true,
  amount,
  ...overrides,
});

describe("collection lines", () => {
  it.each([
    ["35", 3_500],
    ["35,5", 3_550],
  ])("takes %s as cents", (amount, cents) => {
    expect(itemsOf([line(amount)])).toEqual([{ purpose: "ORDINARY_CONTRIBUTION", amount: cents }]);
  });

  it.each(["0", "-1", "1.000,00", ""])("takes nothing from %j", (amount) => {
    expect(itemsOf([line("10"), line(amount, { key: "b" })])).toBeUndefined();
  });

  it("adds up the dues of one kind and skips the unchecked ones", () => {
    const items = itemsOf([
      line("20,00"),
      line("5,00", { key: "b" }),
      line("15", { key: "c", purpose: "EXTRAORDINARY_CONTRIBUTION" }),
      line("", { key: "d", purpose: "SAVINGS_DEPOSIT", selected: false }),
    ]);

    expect(items).toEqual([
      { purpose: "ORDINARY_CONTRIBUTION", amount: 2_500 },
      { purpose: "EXTRAORDINARY_CONTRIBUTION", amount: 1_500 },
    ]);
    expect(totalOf(items ?? [])).toBe(4_000);
  });

  it("has nothing to collect without a checked line", () => {
    expect(itemsOf([line("20", { selected: false })])).toBeUndefined();
  });

  it("starts from what the member owes and marks what is late", () => {
    const lines = linesFrom(
      {
        dues: [
          {
            dueId: "d-1",
            dueType: "ORDINARY",
            period: "2026-12",
            dueDate: "2026-12-15",
            outstanding: 2_000,
          },
        ],
        totalOutstanding: 2_000,
      },
      "2026-12-29",
    );

    expect(lines).toMatchObject([{ key: "d-1", selected: true, amount: "20,00", overdue: true }]);
    expect(lines[0]?.label).toBe("Cuota ordinaria de diciembre de 2026");
    expect(lines[0]?.detail).toContain("Venció el");
  });
});
