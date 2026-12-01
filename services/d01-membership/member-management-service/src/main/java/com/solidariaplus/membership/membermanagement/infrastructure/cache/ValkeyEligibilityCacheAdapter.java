package com.solidariaplus.membership.membermanagement.infrastructure.cache;

import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.port.output.EligibilityCachePort;
import com.solidariaplus.membership.membermanagement.infrastructure.config.AppProperties;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Key {@code <prefix>elig:{memberId}}, TTL {@code app.cache.eligibility-ttl} (60 s); an unavailable
 * cache never fails a request.
 */
@Component
public class ValkeyEligibilityCacheAdapter implements EligibilityCachePort {
    private static final Logger LOG = LoggerFactory.getLogger(ValkeyEligibilityCacheAdapter.class);
    // Atomic compare and set by version: a reader that loaded the row before a commit cannot
    // overwrite the value written after it.
    private static final RedisScript<Long> PUT_IF_NEWER = RedisScript.of("""
            local current = redis.call('GET', KEYS[1])
            if current and cjson.decode(current).version >= tonumber(ARGV[2]) then return 0 end
            redis.call('SET', KEYS[1], ARGV[1], 'PX', ARGV[3])
            return 1
            """, Long.class);

    private final StringRedisTemplate valkey;
    private final JsonMapper mapper;
    private final MemberManagementMetrics metrics;
    private final String prefix;
    private final Duration ttl;

    public ValkeyEligibilityCacheAdapter(
            StringRedisTemplate valkey, JsonMapper mapper, MemberManagementMetrics metrics, AppProperties properties) {
        this.valkey = valkey;
        this.mapper = mapper;
        this.metrics = metrics;
        this.prefix = properties.cache().keyPrefix() + "elig:";
        this.ttl = properties.cache().eligibilityTtl();
    }

    @Override
    public void put(UUID memberId, Eligibility eligibility) {
        degrading("write", () -> {
            valkey.execute(
                    PUT_IF_NEWER,
                    List.of(prefix + memberId),
                    mapper.writeValueAsString(eligibility),
                    String.valueOf(eligibility.version()),
                    String.valueOf(ttl.toMillis()));
            return Optional.empty();
        });
    }

    @Override
    public Optional<Eligibility> get(UUID memberId) {
        return degrading(
                "read",
                () -> Optional.ofNullable(valkey.opsForValue().get(prefix + memberId))
                        .map(json -> mapper.readValue(json, Eligibility.class)));
    }

    private <T> Optional<T> degrading(String operation, Supplier<Optional<T>> action) {
        try {
            return action.get();
        } catch (DataAccessException | JacksonException e) {
            metrics.recordDependencyFailure("valkey", operation);
            LOG.warn(
                    "Valkey unavailable; continuing with authoritative persistence (operation={}, error_type={})",
                    operation,
                    e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
