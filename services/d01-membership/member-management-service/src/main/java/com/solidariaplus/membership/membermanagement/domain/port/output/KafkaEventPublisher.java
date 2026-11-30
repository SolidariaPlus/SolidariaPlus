package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.event.EligibilityChanged;
import com.solidariaplus.membership.membermanagement.domain.event.EligibilityHeartbeat;
import com.solidariaplus.membership.membermanagement.domain.event.MemberAdmitted;
import com.solidariaplus.membership.membermanagement.domain.event.MemberRegistered;
import com.solidariaplus.membership.membermanagement.domain.event.MemberSuspended;
import com.solidariaplus.membership.membermanagement.domain.event.MembershipEnded;
import com.solidariaplus.membership.membermanagement.domain.event.ScreeningMatchFound;

public interface KafkaEventPublisher {
    void publish(MemberRegistered event);

    void publish(MemberAdmitted event);

    void publish(MemberSuspended event);

    void publish(MembershipEnded event);

    void publish(EligibilityChanged event);

    void publish(EligibilityHeartbeat event);

    void publish(ScreeningMatchFound event);
}
