package com.solidariaplus.membership.smartkyconboarding.infrastructure.encryption;

import com.solidariaplus.membership.smartkyconboarding.domain.model.KycFile;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.EncryptionService;
import org.springframework.stereotype.Component;

@Component
public class FieldEncryptionAdapter implements EncryptionService {

    @Override
    public byte[] encrypt(KycFile kycFile, byte[] plaintext) {
        throw new UnsupportedOperationException("FieldEncryptionAdapter.encrypt not implemented yet");
    }

    @Override
    public byte[] decrypt(KycFile kycFile, byte[] ciphertext) {
        throw new UnsupportedOperationException("FieldEncryptionAdapter.decrypt not implemented yet");
    }
}
