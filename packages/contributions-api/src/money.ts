/** Money and rate conversions. Input is converted digit by digit, never through floating point. */

const money = (cents: number, maximumFractionDigits = 2) =>
  new Intl.NumberFormat("es-EC", {
    style: "currency",
    currency: "USD",
    maximumFractionDigits,
  }).format(cents / 100);

export function formatCents(cents: number): string {
  return money(cents);
}

/** Cents with decimals, as interest accrues them. For display only. */
export function formatDecimalCents(cents: string): string {
  return money(Number(cents), 4);
}

// A loop instead of /0+$/, which backtracks quadratically on long runs of "0".
export function trimTrailingZeros(digits: string): string {
  let end = digits.length;
  while (digits[end - 1] === "0") end -= 1;
  return digits.slice(0, end);
}

/** Moves the decimal point of a non-negative decimal string. */
function shiftPoint(value: string, places: number): string {
  const [integer = "0", fraction = ""] = value.split(".");
  const digits = integer + fraction;
  const point = integer.length + places;
  const padded = "0".repeat(Math.max(0, 1 - point)) + digits.padEnd(point, "0");
  const at = Math.max(point, 1);
  const whole = padded.slice(0, at).replace(/^0+(?=\d)/, "");
  const rest = trimTrailingZeros(padded.slice(at));
  return rest ? `${whole}.${rest}` : whole;
}

/** "0.036500" is shown as "3,65 %". */
export function formatPercent(annualRate: string): string {
  return `${shiftPoint(annualRate, 2).replace(".", ",")} %`;
}

/** A typed percentage ("3,65") as the fraction the API takes; at most 4 decimals. */
export function percentToRate(input: string): string | undefined {
  const value = input.trim().replace(",", ".");
  return /^\d{1,3}(\.\d{1,4})?$/.test(value) ? shiftPoint(value, -2) : undefined;
}

/** A typed amount in dollars ("10,50") as positive integer cents. */
export function parseAmountToCents(input: string): number | undefined {
  const match = /^(\d{1,9})(?:[.,](\d{1,2}))?$/.exec(input.trim());
  if (!match) return undefined;
  const cents = Number(match[1]) * 100 + Number((match[2] ?? "").padEnd(2, "0"));
  return cents > 0 ? cents : undefined;
}
