package com.solidaria.savings.adapter.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on {@code @Scheduled}: outbox relay (200 ms), idempotency and revoked-session cleanup. */
@Configuration
@EnableScheduling
public class SchedulingConfig {}
