package com.solidariaplus.membership.membermanagement.infrastructure.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Settings of the adapters, bound and validated at startup so that a missing value of an environment
 * stops the service instead of failing on the first request.
 */
@ConfigurationProperties("app")
@Validated
public record AppProperties(
        @NotNull @Valid Encryption encryption,
        @NotNull @Valid Cache cache,
        @NotNull @Valid Bucket certificates,
        @NotNull @Valid Bucket restrictedLists,
        @NotNull @Valid @DefaultValue Outbox outbox) {

    /** 32 bytes in Base64 each. */
    public record Encryption(@NotBlank String key, @NotBlank String blindIndexKey) {
        @Override
        public String toString() {
            return "Encryption[redacted]";
        }
    }

    /** {@code keyPrefix} is the only part of the keyspace that the Valkey user may access. */
    public record Cache(
            @NotBlank String keyPrefix,
            @NotNull @DefaultValue("60s") Duration eligibilityTtl) {}

    public record Bucket(@NotBlank String bucket) {}

    /** Delivered rows and processed event ids are kept at least as long as the topics keep records. */
    public record Outbox(
            @NotNull @DefaultValue("7d") Duration retention,
            @NotNull @DefaultValue("14d") Duration processedEventsRetention) {}
}
