package com.solidariaplus.savings.interestandcontributions.adapter.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.sentry.Hint;
import io.sentry.SentryEvent;
import io.sentry.protocol.Request;
import io.sentry.protocol.User;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SentryScrubbingTests {

    @Test
    void removesRequestUserAndExceptionDataBeforeSending() {
        SentryEvent event = new SentryEvent(new IllegalStateException("member 123 balance $45"));
        event.setRequest(new Request());
        event.setUser(new User());
        event.setExtras(new HashMap<>(Map.of("requestPayload", "account-holder name")));
        event.setTags(new HashMap<>(Map.of("memberId", "member-123")));

        SentryEvent scrubbed = SentryScrubbingConfiguration.scrub(event, new Hint());

        assertThat(scrubbed.getRequest()).isNull();
        assertThat(scrubbed.getUser()).isNull();
        assertThat(scrubbed.getThrowable()).isNull();
        assertThat(scrubbed.getExtras()).isEmpty();
        assertThat(scrubbed.getTags()).isEmpty();
    }

    @Test
    void scrubsMemberIdentifiersAndNamesFromExtras() {
        SentryEvent event = new SentryEvent(new RuntimeException("failure"));
        event.setExtras(new HashMap<>(Map.of(
                "memberId", "member-123",
                "memberName", "Juan Perez",
                "documentNumber", "12345678",
                "requestPayload", "{\"accountId\":\"acc-1\",\"amount\":4500}")));

        SentryEvent scrubbed = SentryScrubbingConfiguration.scrub(event, new Hint());

        assertThat(scrubbed.getExtras()).isEmpty();
    }

    @Test
    void scrubsMonetaryAmountsFromExceptionMessage() {
        SentryEvent event = new SentryEvent(new IllegalStateException("Insufficient funds: $45.00 for member 123"));
        event.setExtras(new HashMap<>());

        SentryEvent scrubbed = SentryScrubbingConfiguration.scrub(event, new Hint());

        assertThat(scrubbed.getThrowable()).isNull();
    }

    @Test
    void scrubsRequestAndUserCompletely() {
        Request request = new Request();
        request.setQueryString("accountId=acc-1&memberId=member-123");
        request.setHeaders(new HashMap<>(Map.of("Authorization", "Bearer token")));

        User user = new User();
        user.setId("user-123");
        user.setEmail("juan@perez.com");
        user.setUsername("juan.perez");

        SentryEvent event = new SentryEvent(new Exception("error"));
        event.setRequest(request);
        event.setUser(user);

        SentryEvent scrubbed = SentryScrubbingConfiguration.scrub(event, new Hint());

        assertThat(scrubbed.getRequest()).isNull();
        assertThat(scrubbed.getUser()).isNull();
        assertThat(scrubbed.getThrowable()).isNull();
    }

    @Test
    void supportsEventsWithoutOptionalCollections() {
        SentryEvent event = new SentryEvent();
        event.setRequest(new Request());

        SentryEvent scrubbed = SentryScrubbingConfiguration.scrub(event, new Hint());

        assertThat(scrubbed.getRequest()).isNull();
        assertThat(scrubbed).isSameAs(event);
    }
}
