package com.solidariaplus.savings.interestandcontributions.adapter.in.batch;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;

import com.solidariaplus.savings.interestandcontributions.adapter.in.InboundAdapterTest;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.boot.test.context.SpringBootTest;

/** Started as its CronJob starts it, recovering a given date. */
@SpringBootTest(
        properties = {InboundAdapterTest.INBOUND, "spring.grpc.server.port=0"},
        args = {
            "--spring.main.web-application-type=none",
            "--spring.batch.job.enabled=true",
            "--spring.batch.job.name=daily-accrual",
            "--spring.kafka.listener.auto-startup=false",
            "date=2027-01-31"
        })
class DailyAccrualJobTest extends InboundAdapterTest {

    @Test
    void evaluatesArrearsAndAccruesTheRequestedDate() {
        // Mockito resets the mocks only after the test, so the calls of the start-up are still recorded
        InOrder order = inOrder(evaluateArrears, dailyAccrual);
        order.verify(evaluateArrears).evaluate(any(LocalDate.class));
        order.verify(dailyAccrual).accrue(LocalDate.of(2027, 1, 31));
        verifyNoInteractions(monthlyCredit, ordinaryDues);
    }
}
