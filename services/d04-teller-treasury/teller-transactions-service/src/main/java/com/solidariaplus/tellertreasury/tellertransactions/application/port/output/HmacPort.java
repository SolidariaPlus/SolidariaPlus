package com.solidariaplus.tellertreasury.tellertransactions.application.port.output;

/** HMAC-SHA-256 with keys held in SSM Parameter Store. */
public interface HmacPort {

    enum Key {
        RECEIPT,
        WITHDRAWAL_CODE
    }

    byte[] sign(Key key, byte[] content);
}
