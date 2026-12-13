package com.solidariaplus.membership.smartkyconboarding.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.solidariaplus.membership.smartkyconboarding.domain.port.output.SessionRevocation;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;

class DynamoDbSessionRevocationAdapterTest {
    private static final Instant NOW = Instant.parse("2026-11-25T15:20:00Z");
    private static final Instant EXPIRY = Instant.parse("2026-11-25T15:30:00Z");
    private static final String SUBJECT = "member-opaque";
    private static final String SESSION_ID = "0193a1d0-2222-7aaa-8bbb-ccccdddd0002";

    @Test
    void revocationOnAnotherInstanceOverridesNegativeCacheWithinFiveSeconds() {
        DynamoDbClient dynamo = mock(DynamoDbClient.class);
        AtomicBoolean persisted = new AtomicBoolean();
        AtomicLong ticker = new AtomicLong();
        when(dynamo.getItem(any(GetItemRequest.class))).thenAnswer(invocation -> {
            GetItemRequest request = invocation.getArgument(0);
            String key = request.key().get("PK").s();
            if (persisted.get() && key.equals("REVOCATION#SESSION#" + SESSION_ID)) {
                return GetItemResponse.builder()
                        .item(Map.of("expiresAt", number(EXPIRY.getEpochSecond())))
                        .build();
            }
            return GetItemResponse.builder().item(Map.of()).build();
        });
        doAnswer(invocation -> {
                    persisted.set(true);
                    return PutItemResponse.builder().build();
                })
                .when(dynamo)
                .putItem(any(PutItemRequest.class));
        DynamoDbSessionRevocationAdapter otherInstance =
                new DynamoDbSessionRevocationAdapter(dynamo, "smart-kyc-onboarding", ticker::get);
        DynamoDbSessionRevocationAdapter eventInstance =
                new DynamoDbSessionRevocationAdapter(dynamo, "smart-kyc-onboarding", ticker::get);

        assertThat(otherInstance.isRevoked(SUBJECT, SESSION_ID, NOW)).isFalse();
        eventInstance.recordRevocation(revocation());
        assertThat(otherInstance.isRevoked(SUBJECT, SESSION_ID, NOW)).isFalse();

        ticker.addAndGet(DynamoDbSessionRevocationAdapter.NEGATIVE_CACHE_TTL.toNanos() + 1);
        assertThat(otherInstance.isRevoked(SUBJECT, SESSION_ID, NOW)).isTrue();
    }

    @Test
    void duplicateEventWritesAreIdempotent() {
        DynamoDbClient dynamo = mock(DynamoDbClient.class);
        AtomicInteger writes = new AtomicInteger();
        doAnswer(invocation -> {
                    if (writes.incrementAndGet() > 1) {
                        throw ConditionalCheckFailedException.builder().build();
                    }
                    return PutItemResponse.builder().build();
                })
                .when(dynamo)
                .putItem(any(PutItemRequest.class));
        DynamoDbSessionRevocationAdapter adapter = new DynamoDbSessionRevocationAdapter(dynamo, "table");

        assertThatCode(() -> {
                    adapter.recordRevocation(revocation());
                    adapter.recordRevocation(revocation());
                })
                .doesNotThrowAnyException();
    }

    private static SessionRevocation revocation() {
        return new SessionRevocation(
                java.util.UUID.fromString("0193a1e0-0a01-7b2c-8d3e-4f5a6b7c8d01"),
                SUBJECT,
                java.util.UUID.fromString(SESSION_ID),
                SessionRevocation.Scope.SESSION,
                SessionRevocation.Reason.SIGN_OUT,
                NOW,
                EXPIRY);
    }

    private static AttributeValue number(long value) {
        return AttributeValue.builder().n(Long.toString(value)).build();
    }
}
