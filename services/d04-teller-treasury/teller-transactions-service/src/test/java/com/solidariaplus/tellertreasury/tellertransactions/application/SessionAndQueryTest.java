package com.solidariaplus.tellertreasury.tellertransactions.application;

import static com.solidariaplus.tellertreasury.tellertransactions.application.TellerWorld.MEMBER;
import static com.solidariaplus.tellertreasury.tellertransactions.application.TellerWorld.TELLER;
import static com.solidariaplus.tellertreasury.tellertransactions.application.TellerWorld.collection;
import static com.solidariaplus.tellertreasury.tellertransactions.application.TellerWorld.item;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose.SAVINGS_DEPOSIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RevokeSessionUseCase.Command;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort.Filter;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.member.Viewer;
import com.solidariaplus.tellertreasury.tellertransactions.domain.member.ViewerRole;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SessionAndQueryTest {

    private final TellerWorld world = new TellerWorld();
    private final Viewer teller = new Viewer(ViewerRole.TELLER, null);

    @Test
    void appliesSessionEventsOnce() {
        TillSession session = TillSession.open(
                SessionId.random(), TELLER, "ST-01", new MoneyCents(10), LocalDate.of(2026, 10, 1), world.now);
        UUID opened = UUID.randomUUID();

        world.replica.opened(opened, session);
        world.replica.closed(UUID.randomUUID(), session.id(), world.now);
        world.replica.opened(opened, session);

        assertThat(world.sessions.get(session.id()).isOpen()).isFalse();
        assertThatThrownBy(() -> world.replica.closed(UUID.randomUUID(), SessionId.random(), world.now))
                .extracting("code")
                .isEqualTo(DomainException.Code.NOT_FOUND);
    }

    @Test
    void revokesOneSessionOrEverySessionWhileTokensLive() {
        var later = world.now.plusSeconds(600);

        world.revocations.revoke(new Command("sid-1", "user-1", world.now, later));
        world.revocations.revoke(new Command(null, "user-2", world.now, later));
        world.revocations.revoke(new Command("sid-3", "user-3", world.now, world.now));

        assertThat(world.revoked).containsExactlyInAnyOrder("sid-1", "subject:user-2");
    }

    @Test
    void readsAndVerifiesReceipts() {
        world.openSession(0);
        Transaction recorded = world.collections.record(collection(item(SAVINGS_DEPOSIT, 100)));
        Folio folio = recorded.folio().orElseThrow();
        String code = recorded.verificationCode().orElseThrow().value();

        assertThat(world.receipts.receipt(folio, teller).id()).isEqualTo(recorded.id());
        assertThat(world.receipts.verify(folio, new MoneyCents(100), code, teller))
                .isTrue();
        assertThat(world.receipts.verify(folio, new MoneyCents(101), code, teller))
                .isFalse();
        assertThat(world.receipts.verify(new Folio(2026, 9), new MoneyCents(100), code, teller))
                .isFalse();
        Viewer stranger = new Viewer(ViewerRole.MEMBER, new MemberId(UUID.randomUUID()));
        assertThatThrownBy(() -> world.receipts.receipt(folio, stranger)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> world.receipts.receipt(new Folio(2026, 9), teller))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void summarisesAndListsASession() {
        TillSession session = world.openSession(0);
        world.collections.record(collection(item(SAVINGS_DEPOSIT, 100)));
        world.collections.record(collection(item(SAVINGS_DEPOSIT, 50)));
        Filter filter = new Filter(session.id(), null, null);

        assertThat(world.summaries.summary(session.id()).received()).isEqualTo(150);
        var first = world.listing.list(filter, 1, null, teller);
        var second = world.listing.list(filter, 1, first.endCursor(), teller);

        assertThat(first.hasNextPage()).isTrue();
        assertThat(second.hasNextPage()).isFalse();
        assertThat(first.rows().getFirst().memberReference())
                .startsWith("****")
                .endsWith(MEMBER.value().toString().substring(32));
        assertThatThrownBy(() -> world.listing.list(new Filter(null, null, null), 1, null, teller))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> world.listing.list(filter, 0, null, teller)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> world.summaries.summary(SessionId.random())).isInstanceOf(DomainException.class);
    }

    @Test
    void reportsUnavailableDuesWithoutBlockingCollections() {
        world.openSession(0);
        assertThat(world.dues.dues(MEMBER).dues()).isEmpty();
        world.failDues = true;

        assertThatThrownBy(() -> world.dues.dues(MEMBER)).isInstanceOf(IllegalStateException.class);
        assertThat(world.collections
                        .record(collection(item(SAVINGS_DEPOSIT, 1)))
                        .folio())
                .isPresent();
    }
}
