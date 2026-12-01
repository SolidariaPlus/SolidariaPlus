package com.solidariaplus.membership.membermanagement.domain.event;

/**
 * Event published by MS-01. The record components are the {@code data} object of the CloudEvent, as
 * defined by contracts/asyncapi/member-management.asyncapi.yaml.
 */
public sealed interface DomainEvent
        permits MemberRegistered,
                MemberAdmitted,
                MemberSuspended,
                MembershipEnded,
                EligibilityChanged,
                EligibilityHeartbeat {

    /** Kafka key and CloudEvents {@code subject}. */
    String key();
}
