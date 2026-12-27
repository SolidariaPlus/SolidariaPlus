package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.crypto;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.HmacPort;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.EnumMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** HMAC-SHA-256 with the keys of SSM Parameter Store (RF-08-14); the service does not start without them. */
@Component
@OutboundAdapter
public class HmacSha256Adapter implements HmacPort {

    private static final String ALGORITHM = "HmacSHA256";

    private final Map<Key, SecretKeySpec> keys = new EnumMap<>(Key.class);

    public HmacSha256Adapter(
            @Value("${solidaria.teller.hmac.receipt-key}") String receiptKey,
            @Value("${solidaria.teller.hmac.withdrawal-code-key}") String withdrawalCodeKey) {
        keys.put(Key.RECEIPT, key(receiptKey));
        keys.put(Key.WITHDRAWAL_CODE, key(withdrawalCodeKey));
    }

    @Override
    public byte[] sign(Key key, byte[] content) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(keys.get(key));
            return mac.doFinal(content);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA-256 is unavailable", e);
        }
    }

    private static SecretKeySpec key(String secret) {
        if (secret.isBlank()) {
            throw new IllegalStateException("An HMAC key is not configured");
        }
        return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }
}
