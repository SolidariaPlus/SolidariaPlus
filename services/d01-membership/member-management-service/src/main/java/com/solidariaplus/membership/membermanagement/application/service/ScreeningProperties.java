package com.solidariaplus.membership.membermanagement.application.service;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Jaro-Winkler similarity from which a name is a match. */
@ConfigurationProperties("app.screening")
@Validated
public record ScreeningProperties(
        @DecimalMin("0.5") @DecimalMax("1.0") double nameThreshold) {}
