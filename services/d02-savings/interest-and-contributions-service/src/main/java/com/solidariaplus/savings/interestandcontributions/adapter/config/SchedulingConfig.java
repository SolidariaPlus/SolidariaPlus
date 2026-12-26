package com.solidariaplus.savings.interestandcontributions.adapter.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** The outbox relay and the purge of revoked sessions. */
@Configuration
@EnableScheduling
@PersistenceAdapter
public class SchedulingConfig {}
