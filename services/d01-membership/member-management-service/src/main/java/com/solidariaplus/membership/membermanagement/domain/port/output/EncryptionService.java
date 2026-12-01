package com.solidariaplus.membership.membermanagement.domain.port.output;

public interface EncryptionService {
    /** Returns the ciphertext, or {@code null} for a {@code null} value. */
    String encrypt(String plaintext);

    String decrypt(String ciphertext);

    /** Deterministic keyed hash used to search without decrypting. */
    String blindIndex(String plaintext);
}
