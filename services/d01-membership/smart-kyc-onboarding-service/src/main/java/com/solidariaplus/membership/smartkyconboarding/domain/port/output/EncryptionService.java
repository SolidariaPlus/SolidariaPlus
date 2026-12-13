package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;

/**
 * Output port for field-level encryption of personal data.
 */
public interface EncryptionService {

    byte[] encrypt(KycFile kycFile, byte[] plaintext);

    byte[] decrypt(KycFile kycFile, byte[] ciphertext);
}
