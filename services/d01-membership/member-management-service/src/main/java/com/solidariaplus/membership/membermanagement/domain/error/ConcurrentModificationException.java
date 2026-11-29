package com.solidariaplus.membership.membermanagement.domain.error;

public class ConcurrentModificationException extends DomainException {
    public ConcurrentModificationException(String entity) {
        super("CONCURRENT_MODIFICATION", "Concurrent modification detected for: " + entity);
    }
}
