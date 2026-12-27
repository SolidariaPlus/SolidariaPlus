package com.solidariaplus.tellertreasury.tellertransactions.application;

import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.ReversalPolicy;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.CashLimitPolicy;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.LockoutPolicy;
import java.time.Duration;

public record TellerSettings(
        CashLimitPolicy cashLimit,
        ReversalPolicy reversal,
        LockoutPolicy lockout,
        Duration pendingTimeout,
        int compensationAttempts,
        int resolverBatch) {}
