package com.solidariaplus.membership.membermanagement.application.service;

import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.error.ErrorCode;
import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.PersonalData;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;

/** Members and time shared by the unit tests of the application services. */
final class Members {
    static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");
    static final LocalDate TODAY = LocalDate.parse("2026-12-01");
    static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private Members() {}

    static Member candidate() {
        PersonalData data = new PersonalData("name", "identity", "bidx", "phone", "email", "address");
        return Member.register(Uuids.v7(), "000007", BondType.FAMILY_GROUP, data, NOW);
    }

    static Member active() {
        Member member = candidate();
        member.certifyBond(NOW);
        member.admit(12, TODAY, NOW);
        return member;
    }

    static void assertRejected(ThrowingCallable call, ErrorCode code) {
        org.assertj.core.api.Assertions.assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        DomainException.class,
                        e -> org.assertj.core.api.Assertions.assertThat(e.code())
                                .isEqualTo(code));
    }
}
