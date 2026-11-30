package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.OutboxEvent;
import java.util.List;
import java.util.UUID;

public interface OutboxRepository {

    OutboxEvent save(OutboxEvent event);

    List<OutboxEvent> findUnpublished(int limit);

    long countUnpublished();

    void markPublished(UUID eventId);
}
