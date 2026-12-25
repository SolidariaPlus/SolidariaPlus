package com.solidariaplus.savings.interestandcontributions.adapter.in.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import com.solidariaplus.savings.interestandcontributions.adapter.in.InboundAdapterTest;
import java.time.YearMonth;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(
        properties = {
            InboundAdapterTest.INBOUND,
            "spring.grpc.server.port=0",
            "spring.kafka.listener.auto-startup=false"
        })
class ContributionsJobsTest extends InboundAdapterTest {

    @Autowired
    private JobOperator operator;

    @Autowired
    private Map<String, Job> jobs;

    private BatchStatus run(String bean, String name, String value) throws Exception {
        JobParameters parameters =
                new JobParametersBuilder().addString(name, value).toJobParameters();
        return operator.start(jobs.get(bean), parameters).getStatus();
    }

    @Test
    void takeTheMonthOrPeriodToRecover() throws Exception {
        assertThat(run("monthlyCreditJob", "month", "2027-01")).isEqualTo(BatchStatus.COMPLETED);
        assertThat(run("ordinaryDuesJob", "period", "2027-02")).isEqualTo(BatchStatus.COMPLETED);

        verify(monthlyCredit).credit(YearMonth.of(2027, 1));
        verify(ordinaryDues).issue(YearMonth.of(2027, 2));
    }

    @Test
    void aFailedUseCaseFailsTheJob() throws Exception {
        assertThat(run("monthlyCreditJob", "month", "not-a-month")).isEqualTo(BatchStatus.FAILED);
    }
}
