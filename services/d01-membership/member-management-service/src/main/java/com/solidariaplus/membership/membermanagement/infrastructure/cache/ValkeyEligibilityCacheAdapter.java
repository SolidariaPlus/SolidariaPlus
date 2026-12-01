package com.solidariaplus.membership.membermanagement.infrastructure.cache;

import com.solidariaplus.membership.membermanagement.application.observability.MemberManagementMetrics;
import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.port.output.EligibilityCachePort;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Key {@code <prefix>elig:{memberId}}, TTL 60 s; an unavailable cache never fails a request. */
@Component
public class ValkeyEligibilityCacheAdapter implements EligibilityCachePort {
    private static final Logger LOG = LoggerFactory.getLogger(ValkeyEligibilityCacheAdapter.class);
    private static final Duration TTL = Duration.ofSeconds(60);

    private final StringRedisTemplate valkey;
    private final JsonMapper mapper;
    private final MemberManagementMetrics metrics;
    private final String prefix;

    public ValkeyEligibilityCacheAdapter(
            StringRedisTemplate valkey,
            JsonMapper mapper,
            MemberManagementMetrics metrics,
            @Value("${app.cache.key-prefix}") String prefix) {
        this.valkey = valkey;
        this.mapper = mapper;
        this.metrics = metrics;
        this.prefix = prefix + "elig:";
    }

    @Override
    public void put(UUID memberId, Eligibility eligibility) {
        degrading("write", () -> {
            valkey.opsForValue().set(prefix + memberId, mapper.writeValueAsString(eligibility), TTL);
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

    @Override
    public void evict(UUID memberId) {
        degrading("evict", () -> {
            valkey.delete(prefix + memberId);
            return Optional.empty();
        });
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
