package com.solidariaplus.tellertreasury.tellertransactions.domain.receipt;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

public record VerificationCode(String value) {

    public static VerificationCode of(byte[] signature) {
        return new VerificationCode(HexFormat.of().formatHex(signature));
    }

    /** Constant-time comparison. */
    public boolean matches(String candidate) {
        return MessageDigest.isEqual(
                value.getBytes(StandardCharsets.UTF_8), candidate.getBytes(StandardCharsets.UTF_8));
    }
}
