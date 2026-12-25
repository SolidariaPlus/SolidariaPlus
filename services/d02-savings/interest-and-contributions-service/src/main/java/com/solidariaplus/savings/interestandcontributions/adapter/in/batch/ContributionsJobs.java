package com.solidariaplus.savings.interestandcontributions.adapter.in.batch;

import com.solidariaplus.savings.interestandcontributions.adapter.config.InboundAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.in.EvaluateArrearsUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.IssueOrdinaryDuesUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.RunDailyAccrualUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.RunMonthlyCreditUseCase;
import com.solidariaplus.savings.interestandcontributions.domain.BusinessCalendar;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The CronJobs, chosen with {@code spring.batch.job.name}. The argument {@code date}, {@code month} or {@code period}
 * recovers a run missed while the environment was off; every job is safe to repeat.
 */
@Configuration
@InboundAdapter
public class ContributionsJobs {

    private final JobRepository repository;
    private final Clock clock;

    public ContributionsJobs(JobRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Arrears first: they depend on the passage of time, not on the accrual. */
    @Bean
    Job dailyAccrualJob(RunDailyAccrualUseCase accrual, EvaluateArrearsUseCase arrears) {
        return new JobBuilder("daily-accrual", repository)
                .start(step("arrears", parameters -> arrears.evaluate(today())))
                .next(step(
                        "accrual",
                        parameters ->
                                accrual.accrue(parameter(parameters, "date", LocalDate::parse, today().minusDays(1)))))
                .build();
    }

    @Bean
    Job monthlyCreditJob(RunMonthlyCreditUseCase credit) {
        return new JobBuilder("monthly-credit", repository)
                .start(step(
                        "credit",
                        parameters -> credit.credit(parameter(
                                parameters,
                                "month",
                                YearMonth::parse,
                                YearMonth.from(today()).minusMonths(1)))))
                .build();
    }

    @Bean
    Job ordinaryDuesJob(IssueOrdinaryDuesUseCase dues) {
        return new JobBuilder("ordinary-dues-issue", repository)
                .start(step(
                        "issue",
                        parameters ->
                                dues.issue(parameter(parameters, "period", YearMonth::parse, YearMonth.from(today())))))
                .build();
    }

    private LocalDate today() {
        return BusinessCalendar.dateOf(clock.instant());
    }

    private Step step(String name, Consumer<Map<String, Object>> work) {
        return new StepBuilder(name, repository)
                .tasklet((contribution, context) -> {
                    work.accept(context.getStepContext().getJobParameters());
                    return RepeatStatus.FINISHED;
                })
                .build();
    }

    private static <T> T parameter(
            Map<String, Object> parameters, String name, Function<String, T> parser, T otherwise) {
        Object value = parameters.get(name);
        return value == null ? otherwise : parser.apply(value.toString());
    }
}
