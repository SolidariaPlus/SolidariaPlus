package com.solidariaplus.membership.membermanagement.infrastructure.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.port.out.EligibilityCachePort;
import com.solidariaplus.membership.membermanagement.infrastructure.observability.MemberManagementMetrics;
import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class ValkeyEligibilityCacheAdapter implements EligibilityCachePort {

    private static final Logger log = LoggerFactory.getLogger(ValkeyEligibilityCacheAdapter.class);
    private static final String KEY_PREFIX = "mm:elig:";
    private static final Duration TTL = Duration.ofSeconds(60);

    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;
    private final MemberManagementMetrics metrics;

    public ValkeyEligibilityCacheAdapter(
            RedisTemplate<String, String> redisTemplate, ObjectMapper objectMapper, MemberManagementMetrics metrics) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
    }

    @Override
    public void put(MemberId memberId, Eligibility eligibility) {
        String key = KEY_PREFIX + memberId.toString();
        String json;
        try {
            json = objectMapper.writeValueAsString(eligibility);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize eligibility for cache");
        }
        try {
            redisTemplate.opsForValue().set(key, json, TTL);
        } catch (RedisConnectionFailureException | RedisSystemException e) {
            recordCacheDegradation("write", e);
        }
    }

    @Override
    public Optional<Eligibility> get(MemberId memberId) {
        String key = KEY_PREFIX + memberId.toString();
        String json;
        try {
            json = redisTemplate.opsForValue().get(key);
        } catch (RedisConnectionFailureException | RedisSystemException e) {
            recordCacheDegradation("read", e);
            return Optional.empty();
        }
        if (json == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(json, Eligibility.class));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to deserialize cached eligibility");
        }
    }

    @Override
    public void evict(MemberId memberId) {
        String key = KEY_PREFIX + memberId.toString();
        try {
            redisTemplate.delete(key);
        } catch (RedisConnectionFailureException | RedisSystemException e) {
            recordCacheDegradation("evict", e);
        }
    }

    private void recordCacheDegradation(String operation, RuntimeException error) {
        metrics.recordDependencyFailure("valkey", operation);
        log.warn(
                "Valkey unavailable; continuing with authoritative persistence (operation={}, error_type={})",
                operation,
                error.getClass().getSimpleName());
    }
}
