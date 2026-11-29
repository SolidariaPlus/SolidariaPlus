package com.solidariaplus.membership.membermanagement.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ValueObjectTest {

    @Test
    void memberIdShouldBeCreatedFromUUID() {
        UUID uuid = UUID.randomUUID();
        MemberId memberId = MemberId.of(uuid);
        assertThat(memberId.getValue()).isEqualTo(uuid);
    }

    @Test
    void memberIdShouldBeCreatedFromString() {
        String uuidStr = "0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90";
        MemberId memberId = MemberId.fromString(uuidStr);
        assertThat(memberId.toString()).isEqualTo(uuidStr);
    }

    @Test
    void memberIdShouldThrowWhenNull() {
        assertThatThrownBy(() -> MemberId.of(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void memberNumberShouldAcceptValidFormat() {
        MemberNumber mn = MemberNumber.of("123");
        assertThat(mn.getValue()).isEqualTo("123");

        MemberNumber mn2 = MemberNumber.of("0000000001");
        assertThat(mn2.getValue()).isEqualTo("0000000001");
    }

    @Test
    void memberNumberShouldRejectInvalidFormat() {
        assertThatThrownBy(() -> MemberNumber.of("abc")).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> MemberNumber.of("12345678901")).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> MemberNumber.of(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void certificateNumberShouldAcceptPositiveValues() {
        CertificateNumber cn = CertificateNumber.of(1);
        assertThat(cn.getValue()).isEqualTo(1);

        CertificateNumber cn2 = CertificateNumber.of(999999);
        assertThat(cn2.getValue()).isEqualTo(999999);
    }

    @Test
    void certificateNumberShouldRejectZeroOrNegative() {
        assertThatThrownBy(() -> CertificateNumber.of(0)).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> CertificateNumber.of(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void assemblyMinutesShouldBeCreated() {
        LocalDate date = LocalDate.of(2026, 11, 22);
        AssemblyMinutes am = new AssemblyMinutes("AG-2026-07", date);
        assertThat(am.getNumber()).isEqualTo("AG-2026-07");
        assertThat(am.getDate()).isEqualTo(date);
    }

    @Test
    void assemblyMinutesShouldRejectNulls() {
        assertThatThrownBy(() -> new AssemblyMinutes(null, LocalDate.now())).isInstanceOf(NullPointerException.class);

        assertThatThrownBy(() -> new AssemblyMinutes("AG-2026-07", null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void contactDetailsShouldBeCreated() {
        ContactDetails cd = new ContactDetails("phone", "email", "address");
        assertThat(cd.getPhone()).isEqualTo("phone");
        assertThat(cd.getEmail()).isEqualTo("email");
        assertThat(cd.getAddress()).isEqualTo("address");
    }

    @Test
    void contactDetailsShouldAllowPartialUpdates() {
        ContactDetails original = new ContactDetails("phone", "email", "address");

        ContactDetails updated = original.withPhone("new-phone");
        assertThat(updated.getPhone()).isEqualTo("new-phone");
        assertThat(updated.getEmail()).isEqualTo("email");
        assertThat(updated.getAddress()).isEqualTo("address");

        ContactDetails updated2 = updated.withEmail("new-email");
        assertThat(updated2.getPhone()).isEqualTo("new-phone");
        assertThat(updated2.getEmail()).isEqualTo("new-email");
        assertThat(updated2.getAddress()).isEqualTo("address");
    }

    @Test
    void eligibilityShouldCreateInitial() {
        Eligibility e = Eligibility.initial();
        assertThat(e.getVersion()).isEqualTo(1);
        assertThat(e.isCanTransact()).isFalse();
        assertThat(e.isCanApplyForCredit()).isFalse();
        assertThat(e.isCanVote()).isFalse();
        assertThat(e.getRestrictions()).containsExactly(Restriction.PENDING);
    }

    @Test
    void eligibilityShouldCreateActive() {
        Eligibility e = Eligibility.active();
        assertThat(e.isCanTransact()).isTrue();
        assertThat(e.isCanApplyForCredit()).isTrue();
        assertThat(e.isCanVote()).isTrue();
        assertThat(e.getRestrictions()).isEmpty();
    }

    @Test
    void eligibilityShouldCreateSuspended() {
        Eligibility e = Eligibility.suspended();
        assertThat(e.isCanTransact()).isFalse();
        assertThat(e.isCanApplyForCredit()).isFalse();
        assertThat(e.isCanVote()).isFalse();
        assertThat(e.getRestrictions()).containsExactly(Restriction.SUSPENDED);
    }

    @Test
    void eligibilityShouldCreateExcluded() {
        Eligibility e = Eligibility.excluded();
        assertThat(e.getRestrictions()).containsExactly(Restriction.EXCLUDED);
    }

    @Test
    void eligibilityShouldCreateWithdrawn() {
        Eligibility e = Eligibility.withdrawn();
        assertThat(e.getRestrictions()).containsExactly(Restriction.WITHDRAWN);
    }

    @Test
    void eligibilityShouldAllowVersionUpdate() {
        Eligibility e = Eligibility.active();
        Eligibility e2 = e.withVersion(5);
        assertThat(e2.getVersion()).isEqualTo(5);
        assertThat(e2.isCanTransact()).isTrue();
    }

    @Test
    void eligibilityShouldAllowEffectiveAtUpdate() {
        Instant now = Instant.now();
        Instant later = now.plusSeconds(3600);
        Eligibility e = Eligibility.active().withEffectiveAt(later);
        assertThat(e.getEffectiveAt()).isEqualTo(later);
    }

    @Test
    void settlementShouldValidateObligationsNotExceedPosition() {
        UUID settlementId = UUID.randomUUID();
        MemberId memberId = MemberId.random();

        assertThatThrownBy(() ->
                        new Settlement(settlementId, memberId, 1000, 2000, -1000, UUID.randomUUID(), Instant.now()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("obligations exceed position");
    }

    @Test
    void settlementShouldValidateSamePersonNotAuthorize() {
        UUID settlementId = UUID.randomUUID();
        MemberId memberId = MemberId.random();
        UUID person = UUID.randomUUID();
        Settlement settlement = new Settlement(settlementId, memberId, 2000, 1000, 1000, person, Instant.now());

        assertThatThrownBy(() -> settlement.authorize(person, Instant.now()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Same person cannot request and authorize");
    }

    @Test
    void screeningMatchShouldValidateScore() {
        assertThatThrownBy(() -> new ScreeningMatch(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        MemberId.random(),
                        UUID.randomUUID(),
                        "ref",
                        MatchType.IDENTITY_NUMBER,
                        -0.1,
                        Instant.now()))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new ScreeningMatch(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        MemberId.random(),
                        UUID.randomUUID(),
                        "ref",
                        MatchType.IDENTITY_NUMBER,
                        1.1,
                        Instant.now()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
