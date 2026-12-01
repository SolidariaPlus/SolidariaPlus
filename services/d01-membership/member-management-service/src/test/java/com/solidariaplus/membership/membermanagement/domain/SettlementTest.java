package com.solidariaplus.membership.membermanagement.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.model.Settlement;
import com.solidariaplus.membership.membermanagement.domain.model.SettlementStatus;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** RF-01-14, RF-01-15 and RN-01-09; money in cents. */
class SettlementTest {
    private static final UUID REQUESTER = UUID.randomUUID();

    private static Settlement settlement(long position, long obligations) {
        return Settlement.request(UUID.randomUUID(), position, obligations, REQUESTER, Instant.EPOCH);
    }

    private static void assertFails(Runnable operation, ErrorCode code) {
        assertThatThrownBy(operation::run)
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.code()).isEqualTo(code));
    }

    @Test
    void netIsThePositionMinusTheObligations() {
        assertThat(settlement(100_000, 30_000).netCents()).isEqualTo(70_000);
        assertThat(settlement(30_000, 30_000).netCents()).isZero();
    }

    @Test
    void blocksObligationsAboveThePosition() {
        assertFails(() -> settlement(100, 101), ErrorCode.SETTLEMENT_OBLIGATIONS_EXCEED_POSITION);
        assertFails(() -> settlement(-1, 0), ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void needsADifferentPersonToAuthorizeOnce() {
        Settlement pending = settlement(500, 0);

        assertFails(() -> pending.authorize(REQUESTER, Instant.EPOCH), ErrorCode.SAME_PERSON_NOT_ALLOWED);

        Settlement completed = pending.authorize(UUID.randomUUID(), Instant.EPOCH);
        assertThat(completed.status()).isEqualTo(SettlementStatus.COMPLETED);
        assertFails(() -> completed.authorize(UUID.randomUUID(), Instant.EPOCH), ErrorCode.MEMBER_NOT_ELIGIBLE);
    }
}
