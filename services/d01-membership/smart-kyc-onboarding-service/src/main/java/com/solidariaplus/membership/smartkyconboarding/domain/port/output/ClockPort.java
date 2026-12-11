package com.solidariaplus.membership.smartkyconboarding.domain.port.output;

import java.time.Instant;

public interface ClockPort {
    Instant now();
}
