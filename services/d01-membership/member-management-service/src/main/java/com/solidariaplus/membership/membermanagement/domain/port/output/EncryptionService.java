package com.solidariaplus.membership.membermanagement.domain.port.output;

public interface EncryptionService {
    String encrypt(String plaintext);

    String decrypt(String ciphertext);

    String blindIndex(String plaintext);
}
