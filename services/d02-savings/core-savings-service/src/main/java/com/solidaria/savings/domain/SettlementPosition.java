package com.solidaria.savings.domain;

import java.math.BigInteger;
import java.time.Instant;

public record SettlementPosition(
        String accountId,
        BigInteger availableBalanceMinorUnits,
        BigInteger heldBalanceMinorUnits,
        String currencyCode,
        Instant asOf) {}
