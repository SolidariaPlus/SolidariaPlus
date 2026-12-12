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
                EligibilityHeartbeat,
                AuditRecord,
                ScreeningMatchFound {

    /** Kafka key and CloudEvents {@code subject}. */
    String key();

    default String topic() {
        return "member-management.events";
    }

    /** Segment of the CloudEvents {@code type} and {@code dataschema}. */
    default String context() {
        return "membership";
    }
}
