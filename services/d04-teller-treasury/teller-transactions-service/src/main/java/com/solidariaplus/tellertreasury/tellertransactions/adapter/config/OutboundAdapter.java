package com.solidariaplus.tellertreasury.tellertransactions.adapter.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/** Off only in the contexts that start without a database, brokers or remote clients. */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@ConditionalOnProperty(name = "solidaria.teller.outbound.enabled", havingValue = "true", matchIfMissing = true)
public @interface OutboundAdapter {}
