package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.MemberPage;
import com.solidariaplus.membership.membermanagement.domain.model.MemberSearch;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import com.solidariaplus.membership.membermanagement.domain.model.PersonalData;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.domain.port.output.EncryptionService;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionTemplate;

/** The aggregate and its constraints on PostgreSQL, with the migrations of the service. */
class MemberRepositoryIntegrationTest extends AcceptanceTestBase {

    @Autowired
    private MemberRepository members;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private EncryptionService encryption;

    @Test
    void storesAndRebuildsTheWholeAggregate() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Member member = member(UUID.randomUUID().toString(), now);
        member.certifyBond(now);
        member.admit(certificateNumber(), java.time.LocalDate.of(2026, 1, 2), now);
        member.addRestriction(Restriction.CREDIT_DELINQUENCY, now);

        transaction.executeWithoutResult(status -> members.save(member));
        Member stored = members.findById(member.memberId()).orElseThrow();

        assertThat(stored.state()).isEqualTo(member.state());
        assertThat(jdbc.sql("SELECT count(*) FROM member_status_changes WHERE member_id = ?")
                        .param(member.memberId())
                        .query(Long.class)
                        .single())
                .isEqualTo(2);
    }

    @Test
    void numbersStatusChangesWithoutGaps() {
        candidate();
        candidate();

        assertThat(jdbc.sql("SELECT max(change_number) - count(*) FROM member_status_changes")
                        .query(Long.class)
                        .single())
                .isZero();
    }

    @Test
    void refusesASecondMemberWithTheSameIdentityNumber() {
        String blindIndex = UUID.randomUUID().toString();
        transaction.executeWithoutResult(status -> members.save(member(blindIndex, Instant.now())));

        assertThat(members.existsByIdentityNumberBidx(blindIndex)).isTrue();
        assertThatThrownBy(() ->
                        transaction.executeWithoutResult(status -> members.save(member(blindIndex, Instant.now()))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void refusesARepeatedCertificateNumber() {
        UUID first = activeMember();
        int number = jdbc.sql("SELECT certificate_number FROM members WHERE member_id = ?")
                .param(first)
                .query(Integer.class)
                .single();
        UUID second = candidate().memberId();
        signals.bondCertified(Uuids.v7(), second);

        assertThatThrownBy(() -> lifecycle.admit(second, number, java.time.LocalDate.of(2026, 1, 2)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(status(second)).isEqualTo("PENDING");
    }

    @Test
    void searchesByNumberAndStatus() {
        Member member = candidate();

        MemberPage page = members.search(
                new MemberSearch(MemberStatus.PENDING, null, member.memberNumber(), null, null, null, null, 10, false));

        assertThat(page.totalCount()).isEqualTo(1);
        assertThat(page.members()).extracting(Member::memberId).containsExactly(member.memberId());
    }

    private Member member(String blindIndex, Instant at) {
        PersonalData data = new PersonalData(
                encryption.encrypt("Repository Fixture"),
                encryption.encrypt("0000000000"),
                blindIndex,
                encryption.encrypt("p"),
                encryption.encrypt("e"),
                encryption.encrypt("a"));
        String number = String.valueOf(
                500_000_000 + java.util.concurrent.ThreadLocalRandom.current().nextInt(1_000_000));
        return Member.register(Uuids.v7(), number, BondType.NEIGHBOURHOOD, data, at);
    }
}
