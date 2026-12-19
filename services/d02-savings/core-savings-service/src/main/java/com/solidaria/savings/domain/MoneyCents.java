package com.solidaria.savings.domain;

/**
 * Immutable monetary amount represented as integer minor units (cents).
 * Uses 64-bit long arithmetic with overflow-safe operations.
 * Zero float/double usage to avoid floating-point ambiguity.
 *
 * <p>RES-02-03: Money is always represented in minor units.
 */
public record MoneyCents(long cents) {

    /**
     * Creates a MoneyCents from a long value.
     *
     * @param cents the amount in minor units
     * @return a new MoneyCents instance
     */
    public static MoneyCents of(long cents) {
        return new MoneyCents(cents);
    }

    /**
     * Creates a MoneyCents from a decimal string (e.g. "10.50").
     * Parses without using floating-point arithmetic.
     *
     * @param amount the decimal amount string
     * @return a new MoneyCents instance
     * @throws NumberFormatException if the string is not a valid decimal
     */
    public static MoneyCents ofMajorUnits(String amount) {
        if (amount == null || amount.isBlank()) {
            throw new NumberFormatException("Amount must not be null or blank");
        }
        String normalized = amount.trim();
        boolean negative = normalized.startsWith("-");
        if (negative || normalized.startsWith("+")) {
            normalized = normalized.substring(1);
        }
        String[] parts = normalized.split("\\.", -1);
        String major = parts[0].isEmpty() ? "0" : parts[0];
        String minor = parts.length > 1 ? parts[1] : "0";
        if (minor.length() > 2) {
            // Round HALF_UP at the third decimal digit
            char third = minor.charAt(2);
            int roundedMinor = Integer.parseInt(minor.substring(0, 2));
            if (third >= '5') {
                roundedMinor++;
            }
            if (roundedMinor >= 100) {
                major = String.valueOf(Long.parseLong(major) + 1);
                roundedMinor = 0;
            }
            minor = String.format("%02d", roundedMinor);
        } else if (minor.length() == 1) {
            minor = minor + "0";
        } else if (minor.length() == 0) {
            minor = "00";
        }
        long totalCents = Long.parseLong(major) * 100 + Long.parseLong(minor);
        return negative ? new MoneyCents(-totalCents) : new MoneyCents(totalCents);
    }

    /**
     * Adds another amount with overflow-safe arithmetic.
     *
     * @param other the amount to add
     * @return the sum
     * @throws ArithmeticException if the result overflows a long
     */
    public MoneyCents add(MoneyCents other) {
        return new MoneyCents(Math.addExact(cents, other.cents));
    }

    /**
     * Subtracts another amount with overflow-safe arithmetic.
     *
     * @param other the amount to subtract
     * @return the difference
     * @throws ArithmeticException if the result overflows a long
     */
    public MoneyCents subtract(MoneyCents other) {
        return new MoneyCents(Math.subtractExact(cents, other.cents));
    }

    /**
     * Negates this amount.
     *
     * @return the negated amount
     * @throws ArithmeticException if negating overflows a long
     */
    public MoneyCents negate() {
        return new MoneyCents(Math.negateExact(cents));
    }

    /**
     * Multiplies by an integer factor with overflow-safe arithmetic.
     *
     * @param factor the multiplier
     * @return the product
     * @throws ArithmeticException if the result overflows a long
     */
    public MoneyCents multiply(int factor) {
        return new MoneyCents(Math.multiplyExact(cents, factor));
    }

    /**
     * Checks if this amount is negative.
     *
     * @return true if cents is less than zero
     */
    public boolean isNegative() {
        return cents < 0;
    }

    /**
     * Checks if this amount is zero.
     *
     * @return true if cents equals zero
     */
    public boolean isZero() {
        return cents == 0;
    }

    /**
     * Compares this amount to another.
     *
     * @param other the other amount
     * @return negative, zero, or positive depending on ordering
     */
    public int compareTo(MoneyCents other) {
        return Long.compare(cents, other.cents);
    }

    /**
     * Formats the amount as a decimal string with two minor-unit digits.
     *
     * @return formatted string (e.g. "10.50" or "-5.00")
     */
    public String toMajorUnitsString() {
        long major = cents / 100;
        long minor = Math.abs(cents % 100);
        return String.format("%d.%02d", major, minor);
    }
}
