package com.solidariaplus.tellertreasury.tellertransactions.adapter.config;

import com.solidariaplus.tellertreasury.tellertransactions.application.TellerSettings;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.AuthorizeReversalService;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.CashOperationRecorder;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.CollectionService;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.ReceiptIssuer;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.RequestReversalService;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.ReversalReplyService;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.ReversalSaga;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.RevokeSessionService;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.SessionReplicaService;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.TransactionSettlement;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.UncertainTransactionResolver;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.WithdrawalCodeService;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.WithdrawalService;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.AuditPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ContributionDuesPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.FolioPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.HmacPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.OutboxPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ProcessedEventPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ReversalPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.RevokedSessionPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SavingsAccountPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SessionReplicaPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.UnitOfWorkPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.WithdrawalCodePort;
import com.solidariaplus.tellertreasury.tellertransactions.application.query.ListTransactionsService;
import com.solidariaplus.tellertreasury.tellertransactions.application.query.OutstandingDuesService;
import com.solidariaplus.tellertreasury.tellertransactions.application.query.ReceiptQueryService;
import com.solidariaplus.tellertreasury.tellertransactions.application.query.SessionCashSummaryService;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.ReversalPolicy;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.CashLimitPolicy;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.LockoutPolicy;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** The use cases are plain Java; they are wired here to their output adapters. */
@Configuration
@EnableScheduling
@OutboundAdapter
public class UseCaseConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    TellerSettings tellerSettings(
            @Value("${solidaria.teller.single-operation-limit-cents}") long limitCents,
            @Value("${solidaria.teller.reversal-window}") Duration reversalWindow,
            @Value("${solidaria.teller.withdrawal-code.max-attempts}") int maxAttempts,
            @Value("${solidaria.teller.withdrawal-code.lockout}") Duration lockout,
            @Value("${solidaria.teller.resolver.pending-timeout}") Duration pendingTimeout,
            @Value("${solidaria.teller.resolver.compensation-attempts}") int compensationAttempts,
            @Value("${solidaria.teller.resolver.batch-size}") int batchSize) {
        return new TellerSettings(
                new CashLimitPolicy(new MoneyCents(limitCents)),
                new ReversalPolicy(reversalWindow),
                new LockoutPolicy(maxAttempts, lockout),
                pendingTimeout,
                compensationAttempts,
                batchSize);
    }

    @Bean
    ReceiptIssuer receiptIssuer(FolioPort folios, HmacPort hmac, Clock clock) {
        return new ReceiptIssuer(folios, hmac, clock);
    }

    @Bean
    TransactionSettlement transactionSettlement(
            UnitOfWorkPort unitOfWork, TransactionPort transactions, ReceiptIssuer receipts, OutboxPort outbox) {
        return new TransactionSettlement(unitOfWork, transactions, receipts, outbox);
    }

    @Bean
    CashOperationRecorder cashOperationRecorder(
            UnitOfWorkPort unitOfWork,
            TransactionPort transactions,
            SessionReplicaPort sessions,
            SavingsAccountPort savings,
            TransactionSettlement settlement,
            Clock clock) {
        return new CashOperationRecorder(unitOfWork, transactions, sessions, savings, settlement, clock);
    }

    @Bean
    ReversalSaga reversalSaga(
            UnitOfWorkPort unitOfWork,
            TransactionPort transactions,
            ReversalPort reversals,
            SavingsAccountPort savings,
            ReceiptIssuer receipts,
            OutboxPort outbox,
            TellerSettings settings,
            Clock clock) {
        return new ReversalSaga(unitOfWork, transactions, reversals, savings, receipts, outbox, settings, clock);
    }

    @Bean
    CollectionService collectionService(CashOperationRecorder recorder) {
        return new CollectionService(recorder);
    }

    @Bean
    WithdrawalCodeService withdrawalCodeService(
            UnitOfWorkPort unitOfWork,
            WithdrawalCodePort codes,
            HmacPort hmac,
            AuditPort audit,
            TellerSettings settings,
            Clock clock) {
        return new WithdrawalCodeService(unitOfWork, codes, hmac, audit, settings, new SecureRandom(), clock);
    }

    @Bean
    WithdrawalService withdrawalService(
            CashOperationRecorder recorder, WithdrawalCodeService codes, TellerSettings settings) {
        return new WithdrawalService(recorder, codes, settings);
    }

    @Bean
    UncertainTransactionResolver uncertainTransactionResolver(
            UnitOfWorkPort unitOfWork,
            TransactionPort transactions,
            SavingsAccountPort savings,
            TransactionSettlement settlement,
            ReversalSaga saga,
            TellerSettings settings,
            Clock clock) {
        return new UncertainTransactionResolver(unitOfWork, transactions, savings, settlement, saga, settings, clock);
    }

    @Bean
    RequestReversalService requestReversalService(
            UnitOfWorkPort unitOfWork,
            TransactionPort transactions,
            ReversalPort reversals,
            SessionReplicaPort sessions,
            OutboxPort outbox,
            TellerSettings settings,
            Clock clock) {
        return new RequestReversalService(unitOfWork, transactions, reversals, sessions, outbox, settings, clock);
    }

    @Bean
    AuthorizeReversalService authorizeReversalService(
            UnitOfWorkPort unitOfWork,
            TransactionPort transactions,
            ReversalPort reversals,
            SessionReplicaPort sessions,
            AuditPort audit,
            ReversalSaga saga,
            Clock clock) {
        return new AuthorizeReversalService(unitOfWork, transactions, reversals, sessions, audit, saga, clock);
    }

    @Bean
    ReversalReplyService reversalReplyService(
            UnitOfWorkPort unitOfWork,
            ReversalPort reversals,
            ProcessedEventPort processedEvents,
            ReversalSaga saga,
            Clock clock) {
        return new ReversalReplyService(unitOfWork, reversals, processedEvents, saga, clock);
    }

    @Bean
    SessionReplicaService sessionReplicaService(
            UnitOfWorkPort unitOfWork, SessionReplicaPort sessions, ProcessedEventPort processedEvents) {
        return new SessionReplicaService(unitOfWork, sessions, processedEvents);
    }

    @Bean
    RevokeSessionService revokeSessionService(RevokedSessionPort revokedSessions, Clock clock) {
        return new RevokeSessionService(revokedSessions, clock);
    }

    @Bean
    ReceiptQueryService receiptQueryService(TransactionPort transactions, HmacPort hmac) {
        return new ReceiptQueryService(transactions, hmac);
    }

    @Bean
    SessionCashSummaryService sessionCashSummaryService(
            SessionReplicaPort sessions, TransactionPort transactions, TellerSettings settings) {
        return new SessionCashSummaryService(sessions, transactions, settings);
    }

    @Bean
    ListTransactionsService listTransactionsService(TransactionPort transactions, ReversalPort reversals) {
        return new ListTransactionsService(transactions, reversals);
    }

    @Bean
    OutstandingDuesService outstandingDuesService(ContributionDuesPort dues) {
        return new OutstandingDuesService(dues);
    }
}
