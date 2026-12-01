package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidariaplus.membership.membermanagement.domain.event.DomainEvent;
import com.solidariaplus.membership.membermanagement.domain.model.Actor;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.port.output.CurrentActorPort;
import com.solidariaplus.membership.membermanagement.domain.port.output.EventPublisherPort;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** The use cases run against replaced output ports, with no change to the domain or application. */
class PortReplacementIntegrationTest extends AcceptanceTestBase {

    // PublishedEventsPort is implemented by the same adapter, so the heartbeat needs it too.
    @MockitoBean(
            extraInterfaces =
                    com.solidariaplus.membership.membermanagement.domain.port.output.PublishedEventsPort.class)
    private EventPublisherPort events;

    @MockitoBean
    private CurrentActorPort actors;

    @Test
    void registersACandidateThroughReplacedPorts() {
        when(actors.current()).thenReturn(new Actor("replaced", "TELLER"));

        Member member = candidate();

        assertThat(member.memberId()).isNotNull();
        verify(events, atLeastOnce()).publish(any(DomainEvent.class));
        assertThat(unpublished(member.memberId())).isZero();
    }
}
