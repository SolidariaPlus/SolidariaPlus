package com.solidariaplus.membership.membermanagement.domain.service;

import java.util.regex.Pattern;

/**
 * Ecuadorian national identity number (RN-01-02): ten digits, province code 01 to 24 or 30, third
 * digit below 6 and a modulo-10 check digit.
 */
public final class IdentityNumberRules {
    private static final Pattern TEN_DIGITS = Pattern.compile("^[0-9]{10}$");

    private IdentityNumberRules() {}

    public static boolean isValid(String identityNumber) {
        if (identityNumber == null || !TEN_DIGITS.matcher(identityNumber).matches()) {
            return false;
        }
        int province = Integer.parseInt(identityNumber.substring(0, 2));
        boolean knownProvince = (province >= 1 && province <= 24) || province == 30;
        return knownProvince
                && identityNumber.charAt(2) < '6'
                && checkDigit(identityNumber) == digit(identityNumber, 9);
    }

    /** Digits in odd positions are doubled; a product above nine counts as the sum of its digits. */
    private static int checkDigit(String identityNumber) {
        int sum = 0;
        for (int position = 0; position < 9; position++) {
            int product = digit(identityNumber, position) * (position % 2 == 0 ? 2 : 1);
            sum += product > 9 ? product - 9 : product;
        }
        return (10 - sum % 10) % 10;
    }

    private static int digit(String identityNumber, int position) {
        return identityNumber.charAt(position) - '0';
    }
}
