package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.Settlement;
import com.solidariaplus.membership.membermanagement.domain.model.SettlementStatus;
import com.solidariaplus.membership.membermanagement.domain.port.output.SettlementsRepository;
import java.sql.Timestamp;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class SettlementsRepositoryAdapter implements SettlementsRepository {
    private final JdbcClient jdbc;

    public SettlementsRepositoryAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(Settlement settlement) {
        jdbc.sql("""
                        INSERT INTO settlements (settlement_id, member_id, position_cents, obligations_cents, net_cents,
                            requested_by_sub, requested_at, status)
                        VALUES (:id, :memberId, :position, :obligations, :net, :requestedBy, :requestedAt, :status)
                        """)
                .param("id", settlement.settlementId())
                .param("memberId", settlement.memberId())
                .param("position", settlement.positionCents())
                .param("obligations", settlement.obligationsCents())
                .param("net", settlement.netCents())
                .param("requestedBy", settlement.requestedBySub())
                .param("requestedAt", Timestamp.from(settlement.requestedAt()))
                .param("status", settlement.status().name())
                .update();
    }

    @Override
    public Optional<Settlement> findForUpdate(UUID settlementId) {
        return jdbc.sql("""
                        SELECT settlement_id, member_id, position_cents, obligations_cents, requested_by_sub,
                            requested_at, authorized_by_sub, authorized_at, status
                        FROM settlements WHERE settlement_id = :id FOR UPDATE
                        """)
                .param("id", settlementId)
                .query((row, index) -> new Settlement(
                        row.getObject("settlement_id", UUID.class),
                        row.getObject("member_id", UUID.class),
                        row.getLong("position_cents"),
                        row.getLong("obligations_cents"),
                        row.getObject("requested_by_sub", UUID.class),
                        row.getTimestamp("requested_at").toInstant(),
                        row.getObject("authorized_by_sub", UUID.class),
                        Optional.ofNullable(row.getTimestamp("authorized_at"))
                                .map(Timestamp::toInstant)
                                .orElse(null),
                        SettlementStatus.valueOf(row.getString("status"))))
                .optional();
    }

    @Override
    public void updateAuthorization(Settlement settlement) {
        jdbc.sql("""
                        UPDATE settlements SET authorized_by_sub = :by, authorized_at = :at, status = :status
                        WHERE settlement_id = :id
                        """)
                .param("by", settlement.authorizedBySub())
                .param("at", Timestamp.from(settlement.authorizedAt()))
                .param("status", settlement.status().name())
                .param("id", settlement.settlementId())
                .update();
    }
}
