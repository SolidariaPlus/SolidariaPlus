package com.solidariaplus.tellertreasury.tellertransactions.adapter.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/** Active once the use cases are wired (KAN-160). */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@ConditionalOnProperty(name = "solidaria.teller.inbound.enabled", havingValue = "true")
public @interface InboundAdapter {}
