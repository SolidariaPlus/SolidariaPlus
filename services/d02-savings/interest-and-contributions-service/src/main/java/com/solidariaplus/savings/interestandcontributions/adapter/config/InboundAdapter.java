package com.solidariaplus.savings.interestandcontributions.adapter.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/** Active once the use cases are wired (KAN-149). */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@ConditionalOnProperty(name = "solidaria.contributions.inbound.enabled", havingValue = "true")
public @interface InboundAdapter {}
