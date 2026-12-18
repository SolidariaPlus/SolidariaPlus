package com.solidariaplus.membership.membermanagement.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidariaplus.membership.membermanagement.application.event.EligibilityHeartbeatPublisher;
import com.solidariaplus.membership.membermanagement.application.query.MemberQueryService;
import com.solidariaplus.membership.membermanagement.domain.error.DomainException;
import com.solidariaplus.membership.membermanagement.domain.event.EligibilityHeartbeat;
import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.PersonalData;
import com.solidariaplus.membership.membermanagement.domain.model.PublishedEvent;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.domain.port.output.EligibilityCachePort;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.MemberRepository;
import com.solidariaplus.membership.membermanagement.domain.port.output.PublishedEventsPort;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReadModelTest {
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");

    private final MemberRepository members = mock(MemberRepository.class);
    private final EligibilityCachePort cache = mock(EligibilityCachePort.class);
    private final MemberQueryService queries = new MemberQueryService(members, cache);

    private static Member candidate() {
        PersonalData data = new PersonalData("name", "identity", "bidx", "phone", "email", "address");
        return Member.register(Uuids.v7(), "000007", BondType.FAMILY_GROUP, data, NOW);
    }

    @Test
    void aCachedEligibilityDoesNotTouchTheDatabase() {
        Member member = candidate();
        when(cache.get(member.memberId())).thenReturn(Optional.of(member.eligibility()));

        assertThat(queries.eligibility(member.memberId())).isEqualTo(member.eligibility());

        verify(members, never()).findById(any());
    }

    @Test
    void aCacheMissReadsTheDatabaseAndFillsTheCache() {
        Member member = candidate();
        when(cache.get(member.memberId())).thenReturn(Optional.empty());
        when(members.findById(member.memberId())).thenReturn(Optional.of(member));

        assertThat(queries.eligibility(member.memberId())).isEqualTo(member.eligibility());

        verify(cache).put(member.memberId(), member.eligibility());
    }

    @Test
    void anUnknownMemberIsAnError() {
        UUID unknown = Uuids.v7();
        when(members.findById(unknown)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queries.member(unknown)).isInstanceOf(DomainException.class);
    }

    @Test
    void theHeartbeatCarriesTheLastDeliveredEvent() {
        EventPublisherPort events = mock(EventPublisherPort.class);
        PublishedEventsPort published = mock(PublishedEventsPort.class);
        PublishedEvent last = new PublishedEvent(Uuids.v7(), NOW.minusSeconds(5));
        when(published.lastPublished()).thenReturn(Optional.of(last), Optional.empty());
        EligibilityHeartbeatPublisher publisher =
                new EligibilityHeartbeatPublisher(events, published, Clock.fixed(NOW, ZoneOffset.UTC));

        publisher.publishHeartbeat();
        publisher.publishHeartbeat();

        verify(events).publish(new EligibilityHeartbeat(last.occurredAt(), last.eventId(), NOW));
        verify(events).publish(new EligibilityHeartbeat(NOW, null, NOW));
    }
}
