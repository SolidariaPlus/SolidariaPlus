package com.solidariaplus.savings.interestandcontributions.adapter.output.jdbc;

import com.solidariaplus.savings.interestandcontributions.adapter.config.PersistenceAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.output.PaymentPort;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.dues.ContributionPayment;
import com.solidariaplus.savings.interestandcontributions.domain.dues.DueSettlement;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@PersistenceAdapter
public class JdbcPaymentAdapter implements PaymentPort {

    private final JdbcClient jdbc;

    public JdbcPaymentAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean saveIfAbsent(ContributionPayment payment) {
        return jdbc.sql("""
                                INSERT INTO contribution_payments (payment_id, transaction_id, member_id,
                                    amount_cents, unapplied_cents, received_at)
                                VALUES (:id, :transaction, :member, :amount, :unapplied, :receivedAt)
                                ON CONFLICT (payment_id) DO NOTHING
                                """)
                        .param("id", payment.paymentId())
                        .param("transaction", payment.transactionId())
                        .param("member", payment.memberId())
                        .param("amount", payment.amount().cents())
                        .param("unapplied", payment.unapplied().cents())
                        .param("receivedAt", SqlTypes.timestamp(payment.receivedAt()))
                        .update()
                == 1;
    }

    @Override
    public Optional<ContributionPayment> findById(UUID paymentId) {
        return jdbc.sql("SELECT * FROM contribution_payments WHERE payment_id = :id")
                .param("id", paymentId)
                .query((row, index) -> new ContributionPayment(
                        row.getObject("payment_id", UUID.class),
                        row.getObject("transaction_id", UUID.class),
                        row.getObject("member_id", UUID.class),
                        MoneyCents.of(row.getLong("amount_cents")),
                        MoneyCents.of(row.getLong("unapplied_cents")),
                        SqlTypes.instant(row, "received_at")))
                .optional();
    }

    @Override
    public void saveAllocations(List<DueSettlement> allocations) {
        allocations.forEach(allocation -> jdbc.sql("""
                        INSERT INTO due_settlements (payment_id, due_id, amount_cents)
                        VALUES (:payment, :due, :amount)
                        """)
                .param("payment", allocation.paymentId())
                .param("due", allocation.dueId())
                .param("amount", allocation.amount().cents())
                .update());
    }

    @Override
    public List<DueSettlement> findAllocations(UUID paymentId) {
        return jdbc.sql("SELECT * FROM due_settlements WHERE payment_id = :payment ORDER BY due_id")
                .param("payment", paymentId)
                .query((row, index) -> new DueSettlement(
                        row.getObject("payment_id", UUID.class),
                        row.getObject("due_id", UUID.class),
                        MoneyCents.of(row.getLong("amount_cents")),
                        SqlTypes.instant(row, "reversed_at")))
                .list();
    }

    @Override
    public void markReversed(List<DueSettlement> allocations) {
        allocations.forEach(allocation -> jdbc.sql("""
                        UPDATE due_settlements SET reversed_at = :at
                        WHERE payment_id = :payment AND due_id = :due
                        """)
                .param("at", SqlTypes.timestamp(allocation.reversedAt()))
                .param("payment", allocation.paymentId())
                .param("due", allocation.dueId())
                .update());
    }
}
