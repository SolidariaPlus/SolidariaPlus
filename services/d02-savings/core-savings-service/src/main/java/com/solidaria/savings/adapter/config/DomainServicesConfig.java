package com.solidaria.savings.adapter.config;

import com.solidaria.savings.domain.service.DailyReconciliationEvaluator;
import com.solidaria.savings.domain.service.EligibilityPolicy;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
import com.solidaria.savings.domain.service.PrudentialLimitEvaluator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Domain services are plain classes with no framework imports; the adapter layer registers them as beans. */
@Configuration
public class DomainServicesConfig {

    @Bean
    EligibilityPolicy eligibilityPolicy() {
        return new EligibilityPolicy();
    }

    @Bean
    EventReplayRebuilder eventReplayRebuilder() {
        return new EventReplayRebuilder();
    }

    @Bean
    PrudentialLimitEvaluator prudentialLimitEvaluator() {
        return new PrudentialLimitEvaluator();
    }

    @Bean
    DailyReconciliationEvaluator dailyReconciliationEvaluator() {
        return new DailyReconciliationEvaluator();
    }
}
