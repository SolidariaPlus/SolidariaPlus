package com.solidariaplus.membership.membermanagement.infrastructure.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.MemberId;
import com.solidariaplus.membership.membermanagement.domain.port.out.EligibilityCachePort;
import java.time.Duration;
import java.util.Optional;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class ValkeyEligibilityCacheAdapter implements EligibilityCachePort {

    private static final String KEY_PREFIX = "mm:elig:";
    private static final Duration TTL = Duration.ofSeconds(60);

    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper;

    public ValkeyEligibilityCacheAdapter(RedisTemplate<String, String> redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public void put(MemberId memberId, Eligibility eligibility) {
        String key = KEY_PREFIX + memberId.toString();
        try {
            String json = objectMapper.writeValueAsString(eligibility);
            redisTemplate.opsForValue().set(key, json, TTL);
        } catch (Exception e) {
            throw new RuntimeException("Failed to cache eligibility", e);
        }
    }

    @Override
    public Optional<Eligibility> get(MemberId memberId) {
        String key = KEY_PREFIX + memberId.toString();
        String json = redisTemplate.opsForValue().get(key);
        if (json == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(json, Eligibility.class));
        } catch (Exception e) {
            throw new RuntimeException("Failed to deserialize eligibility", e);
        }
    }

    @Override
    public void evict(MemberId memberId) {
        String key = KEY_PREFIX + memberId.toString();
        redisTemplate.delete(key);
    }
}
