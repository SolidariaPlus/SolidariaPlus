package com.solidariaplus.savings.interestandcontributions.adapter.config;

import com.solidariaplus.savings.interestandcontributions.application.ContributionsSettings;
import com.solidariaplus.savings.interestandcontributions.application.command.ArrearsEvaluationService;
import com.solidariaplus.savings.interestandcontributions.application.command.ArrearsUpdater;
import com.solidariaplus.savings.interestandcontributions.application.command.DailyAccrualService;
import com.solidariaplus.savings.interestandcontributions.application.command.DueIssuer;
import com.solidariaplus.savings.interestandcontributions.application.command.ExtraordinaryDueService;
import com.solidariaplus.savings.interestandcontributions.application.command.MonthlyCreditService;
import com.solidariaplus.savings.interestandcontributions.application.command.OrdinaryDuesService;
import com.solidariaplus.savings.interestandcontributions.application.command.ReceivePaymentService;
import com.solidariaplus.savings.interestandcontributions.application.command.ReplicateMemberService;
import com.solidariaplus.savings.interestandcontributions.application.command.ReversePaymentService;
import com.solidariaplus.savings.interestandcontributions.application.command.RevokeSessionService;
import com.solidariaplus.savings.interestandcontributions.application.command.RunExecutor;
import com.solidariaplus.savings.interestandcontributions.application.command.SetInterestRateService;
import com.solidariaplus.savings.interestandcontributions.application.port.output.AccrualPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.ArrearsStatusPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.AuditPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.ClosingBalancePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.DuePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.InterestCreditPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.InterestRatePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.MemberReplicaPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.MonthlyCreditPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.OutboxPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.PaymentPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.ProcessedEventPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RevokedSessionPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RunMonitorPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RunPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import com.solidariaplus.savings.interestandcontributions.application.query.InterestReconciliationService;
import com.solidariaplus.savings.interestandcontributions.application.query.ListInterestRatesService;
import com.solidariaplus.savings.interestandcontributions.application.query.MemberDuesService;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Builds the use cases, which are plain Java, over the adapters. */
@Configuration
@PersistenceAdapter
@EnableConfigurationProperties(ContributionsProperties.class)
public class UseCaseConfig {

    @Bean
    ContributionsSettings contributionsSettings(ContributionsProperties properties) {
        return properties.settings();
    }

    @Bean
    RunExecutor runExecutor(
            RunPort runs, TransactionPort transactions, RunMonitorPort monitor, AuditPort audit, Clock clock) {
        return new RunExecutor(runs, transactions, monitor, audit, clock);
    }

    @Bean
    ArrearsUpdater arrearsUpdater(
            DuePort dues, ArrearsStatusPort statuses, OutboxPort outbox, ContributionsSettings settings, Clock clock) {
        return new ArrearsUpdater(dues, statuses, outbox, settings, clock);
    }

    @Bean
    DueIssuer dueIssuer(
            RunExecutor runs,
            MemberReplicaPort members,
            DuePort dues,
            TransactionPort transactions,
            ContributionsSettings settings) {
        return new DueIssuer(runs, members, dues, transactions, settings);
    }

    @Bean
    DailyAccrualService dailyAccrual(
            RunExecutor runs,
            ClosingBalancePort balances,
            AccrualPort accruals,
            InterestRatePort rates,
            OutboxPort outbox,
            TransactionPort transactions,
            ContributionsSettings settings,
            Clock clock) {
        return new DailyAccrualService(runs, balances, accruals, rates, outbox, transactions, settings, clock);
    }

    @Bean
    MonthlyCreditService monthlyCredit(
            RunExecutor runs,
            RunPort runHistory,
            AccrualPort accruals,
            MonthlyCreditPort credits,
            InterestCreditPort commands,
            TransactionPort transactions,
            RunMonitorPort monitor,
            ContributionsSettings settings,
            Clock clock) {
        return new MonthlyCreditService(
                runs, runHistory, accruals, credits, commands, transactions, monitor, settings, clock);
    }

    @Bean
    OrdinaryDuesService ordinaryDues(RunExecutor runs, DueIssuer issuer, ContributionsSettings settings) {
        return new OrdinaryDuesService(runs, issuer, settings);
    }

    @Bean
    ExtraordinaryDueService extraordinaryDue(RunExecutor runs, DueIssuer issuer, AuditPort audit, Clock clock) {
        return new ExtraordinaryDueService(runs, issuer, audit, clock);
    }

    @Bean
    ArrearsEvaluationService arrearsEvaluation(
            DuePort dues, ArrearsUpdater arrears, TransactionPort transactions, ContributionsSettings settings) {
        return new ArrearsEvaluationService(dues, arrears, transactions, settings);
    }

    @Bean
    ReceivePaymentService receivePayment(
            ProcessedEventPort processed,
            MemberReplicaPort members,
            DuePort dues,
            PaymentPort payments,
            ArrearsUpdater arrears,
            TransactionPort transactions,
            AuditPort audit,
            Clock clock) {
        return new ReceivePaymentService(processed, members, dues, payments, arrears, transactions, audit, clock);
    }

    @Bean
    ReversePaymentService reversePayment(
            ProcessedEventPort processed,
            DuePort dues,
            PaymentPort payments,
            ArrearsUpdater arrears,
            OutboxPort outbox,
            TransactionPort transactions,
            AuditPort audit,
            Clock clock) {
        return new ReversePaymentService(processed, dues, payments, arrears, outbox, transactions, audit, clock);
    }

    @Bean
    SetInterestRateService setInterestRate(
            InterestRatePort rates,
            TransactionPort transactions,
            ContributionsSettings settings,
            AuditPort audit,
            Clock clock) {
        return new SetInterestRateService(rates, transactions, settings, audit, clock);
    }

    @Bean
    ReplicateMemberService replicateMember(
            ProcessedEventPort processed, MemberReplicaPort members, TransactionPort transactions) {
        return new ReplicateMemberService(processed, members, transactions);
    }

    @Bean
    RevokeSessionService revokeSession(RevokedSessionPort sessions, TransactionPort transactions, Clock clock) {
        return new RevokeSessionService(sessions, transactions, clock);
    }

    @Bean
    ListInterestRatesService listInterestRates(InterestRatePort rates, TransactionPort transactions) {
        return new ListInterestRatesService(rates, transactions);
    }

    @Bean
    MemberDuesService memberDues(
            MemberReplicaPort members, DuePort dues, ArrearsStatusPort arrears, TransactionPort transactions) {
        return new MemberDuesService(members, dues, arrears, transactions);
    }

    @Bean
    InterestReconciliationService interestReconciliation(
            AccrualPort accruals, MonthlyCreditPort credits, TransactionPort transactions) {
        return new InterestReconciliationService(accruals, credits, transactions);
    }
}
