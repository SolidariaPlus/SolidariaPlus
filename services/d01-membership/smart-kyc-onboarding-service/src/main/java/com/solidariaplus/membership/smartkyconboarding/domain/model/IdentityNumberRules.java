package com.solidariaplus.membership.smartkyconboarding.domain.model;

import java.util.regex.Pattern;

/** Ecuadorian identity number validation required by RN-01-02. */
public final class IdentityNumberRules {
    private static final Pattern TEN_DIGITS = Pattern.compile("[0-9]{10}");

    private IdentityNumberRules() {}

    public static boolean isValid(String identityNumber) {
        if (identityNumber == null || !TEN_DIGITS.matcher(identityNumber).matches()) {
            return false;
        }
        int province = (identityNumber.charAt(0) - '0') * 10 + identityNumber.charAt(1) - '0';
        boolean knownProvince = (province >= 1 && province <= 24) || province == 30;
        if (!knownProvince || identityNumber.charAt(2) >= '6') {
            return false;
        }
        int sum = 0;
        for (int position = 0; position < 9; position++) {
            int digit = identityNumber.charAt(position) - '0';
            int product = digit * (position % 2 == 0 ? 2 : 1);
            sum += product > 9 ? product - 9 : product;
        }
        int checkDigit = (10 - sum % 10) % 10;
        return checkDigit == identityNumber.charAt(9) - '0';
    }
}
