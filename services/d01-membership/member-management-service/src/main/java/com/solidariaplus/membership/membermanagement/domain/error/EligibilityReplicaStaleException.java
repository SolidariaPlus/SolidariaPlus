package com.solidariaplus.membership.membermanagement.domain.error;

public class EligibilityReplicaStaleException extends DomainException {
    public EligibilityReplicaStaleException(String memberId) {
        super("ELIGIBILITY_REPLICA_STALE", "Eligibility replica is stale for member: " + memberId);
    }
}
