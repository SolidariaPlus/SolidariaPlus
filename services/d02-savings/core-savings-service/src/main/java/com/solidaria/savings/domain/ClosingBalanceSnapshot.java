package com.solidaria.savings.domain;

import java.math.BigInteger;
import java.time.Instant;

public record ClosingBalanceSnapshot(
        String accountId, BigInteger balanceMinorUnits, String currencyCode, Instant closedAt) {}
