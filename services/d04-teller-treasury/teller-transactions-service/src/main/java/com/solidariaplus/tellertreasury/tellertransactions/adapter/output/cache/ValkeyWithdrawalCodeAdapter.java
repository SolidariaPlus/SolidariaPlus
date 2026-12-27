package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.cache;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.WithdrawalCodePort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.CodeAttempt;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.CodeChallenge;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Hash {@code wcode:{memberId}} with codeHmac, attempts and issuedAt; it expires with the code (RF-08-03). */
@Component
@OutboundAdapter
public class ValkeyWithdrawalCodeAdapter implements WithdrawalCodePort {

    private static final String CODE = "wcode";
    private static final String LOCK = "wcode-lock";
    private static final String HMAC = "codeHmac";
    private static final String ATTEMPTS = "attempts";
    private static final String ISSUED_AT = "issuedAt";
    private static final int CONTENTION_RETRIES = 5;

    private final StringRedisTemplate valkey;
    private final ValkeyKeys keys;

    public ValkeyWithdrawalCodeAdapter(StringRedisTemplate valkey, ValkeyKeys keys) {
        this.valkey = valkey;
        this.keys = keys;
    }

    @Override
    public void save(MemberId memberId, CodeChallenge challenge) {
        String key = keys.of(CODE, memberId.value());
        Map<String, String> fields = Map.of(
                HMAC, Base64.getEncoder().encodeToString(challenge.codeHmac()),
                ATTEMPTS, Integer.toString(challenge.failedAttempts()),
                ISSUED_AT, challenge.issuedAt().toString());
        valkey.execute(new SessionCallback<List<Object>>() {
            @Override
            @SuppressWarnings("unchecked")
            public <K, V> List<Object> execute(RedisOperations<K, V> operations) throws DataAccessException {
                RedisOperations<String, String> redis = (RedisOperations<String, String>) operations;
                redis.multi();
                redis.delete(key);
                redis.opsForHash().putAll(key, fields);
                redis.expireAt(key, challenge.expiresAt());
                return redis.exec();
            }
        });
    }

    /** Optimistic lock: a concurrent attempt on the same code makes this one read it again. */
    @Override
    public Optional<CodeAttempt> attempt(MemberId memberId, Function<CodeChallenge, CodeAttempt> attempt) {
        String key = keys.of(CODE, memberId.value());
        for (int retry = 0; retry < CONTENTION_RETRIES; retry++) {
            Applied applied = valkey.execute(new SessionCallback<Applied>() {
                @Override
                @SuppressWarnings("unchecked")
                public <K, V> Applied execute(RedisOperations<K, V> operations) throws DataAccessException {
                    return apply((RedisOperations<String, String>) operations, key, attempt);
                }
            });
            if (applied.stored()) {
                return applied.result();
            }
        }
        throw new DomainException(DomainException.Code.CONCURRENT_MODIFICATION, "The code is being verified");
    }

    @Override
    public void lock(MemberId memberId, Instant until) {
        String key = keys.of(LOCK, memberId.value());
        valkey.opsForValue().set(key, until.toString());
        valkey.expireAt(key, until);
    }

    @Override
    public Optional<Instant> lockedUntil(MemberId memberId) {
        return Optional.ofNullable(valkey.opsForValue().get(keys.of(LOCK, memberId.value())))
                .map(Instant::parse);
    }

    private record Applied(boolean stored, Optional<CodeAttempt> result) {}

    private static Applied apply(
            RedisOperations<String, String> redis, String key, Function<CodeChallenge, CodeAttempt> attempt) {
        redis.watch(key);
        Map<Object, Object> fields = redis.opsForHash().entries(key);
        if (fields.isEmpty()) {
            redis.unwatch();
            return new Applied(true, Optional.empty());
        }
        CodeAttempt result = attempt.apply(new CodeChallenge(
                Base64.getDecoder().decode((String) fields.get(HMAC)),
                Integer.parseInt((String) fields.get(ATTEMPTS)),
                Instant.parse((String) fields.get(ISSUED_AT))));
        redis.multi();
        result.remaining()
                .ifPresentOrElse(
                        next -> redis.opsForHash().put(key, ATTEMPTS, Integer.toString(next.failedAttempts())),
                        () -> redis.delete(key));
        List<Object> executed = redis.exec();
        boolean stored = executed != null && !executed.isEmpty();
        return new Applied(stored, Optional.of(result));
    }
}
