package com.solidariaplus.membership.smartkyconboarding.infrastructure.security;

import com.solidariaplus.membership.smartkyconboarding.domain.port.output.SessionRevocation;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.SessionRevocationPort;
import com.solidariaplus.membership.smartkyconboarding.infrastructure.persistence.KycFileEntity;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.PutItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

/** DynamoDB-owned session revocation state with a bounded, invalidatable local authorization cache. */
public final class DynamoDbSessionRevocationAdapter implements SessionRevocationPort {
    static final Duration NEGATIVE_CACHE_TTL = Duration.ofSeconds(4);
    static final String DEFAULT_TABLE = "smart-kyc-onboarding";
    private static final int MAX_CACHE_ENTRIES = 10_000;
    private static final String TTL_ATTRIBUTE = "expiresAt";

    private final DynamoDbClient dynamo;
    private final DynamoDbTable<KycFileEntity> enhancedTable;
    private final String tableName;
    private final LongSupplier ticker;
    private final ConcurrentHashMap<String, CachedState> cache = new ConcurrentHashMap<>();

    public DynamoDbSessionRevocationAdapter(DynamoDbClient dynamo, String tableName) {
        this(dynamo, tableName, System::nanoTime);
    }

    DynamoDbSessionRevocationAdapter(DynamoDbClient dynamo, String tableName, LongSupplier ticker) {
        this.dynamo = dynamo;
        this.enhancedTable = null;
        this.tableName = tableName;
        this.ticker = ticker;
    }

    public DynamoDbSessionRevocationAdapter(DynamoDbEnhancedClient enhancedClient, String tableName) {
        this.dynamo = null;
        this.enhancedTable = enhancedClient.table(tableName, TableSchema.fromBean(KycFileEntity.class));
        this.tableName = tableName;
        this.ticker = System::nanoTime;
    }

    @Override
    public boolean isRevoked(String subject, Instant at) {
        return isRevoked(subject, null, at);
    }

    @Override
    public boolean isRevoked(String subject, String sessionId, Instant at) {
        boolean subjectRevoked = isKeyRevoked("SUBJECT#" + subject, at);
        return subjectRevoked || (sessionId != null && isKeyRevoked("SESSION#" + sessionId, at));
    }

    @Override
    public void recordRevocation(SessionRevocation revocation) {
        String key = revocation.scope() == SessionRevocation.Scope.SESSION
                ? "SESSION#" + revocation.sessionId()
                : "SUBJECT#" + revocation.subject();
        long expiry = revocation.tokensExpireBy().getEpochSecond();
        try {
            if (enhancedTable != null) {
                KycFileEntity item = new KycFileEntity();
                item.setPk("REVOCATION#" + key);
                item.setSk("STATE");
                item.setEntity("SessionRevocation");
                item.setExpiresAt(expiry);
                item.setActorSub(revocation.subject());
                item.setDocumentId(
                        revocation.sessionId() == null
                                ? null
                                : revocation.sessionId().toString());
                item.setAccessId(revocation.eventId().toString());
                item.setAccessedAt(revocation.revokedAt().toString());
                enhancedTable.putItem(PutItemEnhancedRequest.builder(KycFileEntity.class)
                        .item(item)
                        .conditionExpression(Expression.builder()
                                .expression("attribute_not_exists(#ttl) OR #ttl < :expiry")
                                .expressionNames(Map.of("#ttl", TTL_ATTRIBUTE))
                                .expressionValues(Map.of(":expiry", number(expiry)))
                                .build())
                        .build());
            } else {
                Map<String, AttributeValue> item = Map.of(
                        "PK",
                        string("REVOCATION#" + key),
                        "SK",
                        string("STATE"),
                        TTL_ATTRIBUTE,
                        number(expiry),
                        "eventId",
                        string(revocation.eventId().toString()),
                        "revokedAt",
                        number(revocation.revokedAt().getEpochSecond()));
                dynamo.putItem(PutItemRequest.builder()
                        .tableName(tableName)
                        .item(item)
                        .conditionExpression("attribute_not_exists(#ttl) OR #ttl < :expiry")
                        .expressionAttributeNames(Map.of("#ttl", TTL_ATTRIBUTE))
                        .expressionAttributeValues(Map.of(":expiry", number(expiry)))
                        .build());
            }
        } catch (ConditionalCheckFailedException alreadyRecordedOrOlder) {
            // Re-delivery is safe; an older duplicate must not shorten a live revocation.
        }
        invalidate(key);
        if (revocation.scope() == SessionRevocation.Scope.ALL_SESSIONS) {
            invalidate("SUBJECT#" + revocation.subject());
        }
    }

    private boolean isKeyRevoked(String key, Instant at) {
        CachedState cached = cache.get(key);
        long nowNanos = ticker.getAsLong();
        if (cached != null && cached.validUntilNanos() > nowNanos) {
            return cached.revoked();
        }
        Long expiry = readExpiry(key);
        boolean revoked = expiry != null && expiry > at.getEpochSecond();
        long validUntil = revoked
                ? nowNanos + Duration.between(at, Instant.ofEpochSecond(expiry)).toNanos()
                : nowNanos + NEGATIVE_CACHE_TTL.toNanos();
        if (cache.size() >= MAX_CACHE_ENTRIES) {
            cache.entrySet().removeIf(entry -> entry.getValue().validUntilNanos() <= nowNanos);
            if (cache.size() >= MAX_CACHE_ENTRIES) {
                cache.clear();
            }
        }
        cache.put(key, new CachedState(revoked, validUntil));
        return revoked;
    }

    private Long readExpiry(String key) {
        if (enhancedTable != null) {
            KycFileEntity item = enhancedTable.getItem(GetItemEnhancedRequest.builder()
                    .key(Key.builder()
                            .partitionValue("REVOCATION#" + key)
                            .sortValue("STATE")
                            .build())
                    .consistentRead(true)
                    .build());
            return item == null ? null : item.getExpiresAt();
        }
        Map<String, AttributeValue> item = dynamo.getItem(GetItemRequest.builder()
                        .tableName(tableName)
                        .key(Map.of("PK", string("REVOCATION#" + key), "SK", string("STATE")))
                        .consistentRead(true)
                        .build())
                .item();
        AttributeValue expiryValue = item.get(TTL_ATTRIBUTE);
        return expiryValue == null ? null : Long.parseLong(expiryValue.n());
    }

    private void invalidate(String key) {
        cache.remove(key);
    }

    private static AttributeValue string(String value) {
        return AttributeValue.builder().s(value).build();
    }

    private static AttributeValue number(long value) {
        return AttributeValue.builder().n(Long.toString(value)).build();
    }

    private record CachedState(boolean revoked, long validUntilNanos) {}
}
