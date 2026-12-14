package com.solidaria.savings.adapter.config;

import com.solidaria.savings.domain.service.EligibilityPolicy;
import com.solidaria.savings.domain.service.EventReplayRebuilder;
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
}
