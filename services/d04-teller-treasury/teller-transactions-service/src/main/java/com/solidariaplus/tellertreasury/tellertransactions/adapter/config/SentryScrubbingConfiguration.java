package com.solidariaplus.tellertreasury.tellertransactions.adapter.config;

import io.sentry.SentryEvent;
import io.sentry.SentryOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SentryScrubbingConfiguration {

    @Bean
    SentryOptions.BeforeSendCallback sentryBeforeSendCallback() {
        return SentryScrubbingConfiguration::scrub;
    }

    static SentryEvent scrub(SentryEvent event, io.sentry.Hint hint) {
        event.setRequest(null);
        event.setUser(null);
        event.setMessage(null);
        event.setThrowable(null);
        event.getContexts().clear();
        if (event.getExtras() != null) {
            event.getExtras().clear();
        }
        if (event.getTags() != null) {
            event.getTags().clear();
        }
        if (event.getBreadcrumbs() != null) {
            event.getBreadcrumbs().clear();
        }
        return event;
    }
}
