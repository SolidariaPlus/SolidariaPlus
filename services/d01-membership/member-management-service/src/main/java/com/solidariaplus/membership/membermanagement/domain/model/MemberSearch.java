package com.solidariaplus.membership.membermanagement.domain.model;

import java.time.Instant;

/**
 * Filters and keyset window over the member register, ordered by member number. Every filter is
 * optional; {@code registeredBefore} is exclusive. With {@code backward} the window is taken from the
 * end of the range.
 */
public record MemberSearch(
        MemberStatus status,
        BondType bondType,
        String memberNumber,
        Instant registeredFrom,
        Instant registeredBefore,
        String after,
        String before,
        int size,
        boolean backward) {}
