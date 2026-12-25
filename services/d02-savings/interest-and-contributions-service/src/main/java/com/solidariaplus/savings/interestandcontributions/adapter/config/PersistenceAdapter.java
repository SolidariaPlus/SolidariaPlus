package com.solidariaplus.savings.interestandcontributions.adapter.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/** Database, brokers and remote clients; off only in the tests that run without them. */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@ConditionalOnProperty(
        name = "solidaria.contributions.persistence.enabled",
        havingValue = "true",
        matchIfMissing = true)
public @interface PersistenceAdapter {}
