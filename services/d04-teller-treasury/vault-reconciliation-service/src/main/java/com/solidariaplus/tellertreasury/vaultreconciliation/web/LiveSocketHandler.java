package com.solidariaplus.tellertreasury.vaultreconciliation.web;

import com.solidariaplus.tellertreasury.vaultreconciliation.service.RevokedSessions;
import com.solidariaplus.tellertreasury.vaultreconciliation.service.SessionNotice;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.convert.converter.Converter;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Live messages of the sessions. A browser cannot send headers on a WebSocket, so the first message carries the
 * token: {@code {"type":"authenticate","token":"..."}}. Nothing is sent before that.
 */
@Component
public class LiveSocketHandler extends TextWebSocketHandler {

    private static final Logger LOG = LoggerFactory.getLogger(LiveSocketHandler.class);
    private static final Duration AUTHENTICATION_TIME = Duration.ofSeconds(10);
    private static final int SEND_TIME_LIMIT_MS = 2_000;
    private static final int SEND_BUFFER_BYTES = 64 * 1024;

    private record Waiting(WebSocketSession socket, Instant since) {}

    private record Subscriber(WebSocketSession socket, Jwt token, Set<String> roles) {}

    private final Map<String, Waiting> waiting = new ConcurrentHashMap<>();
    private final Map<String, Subscriber> subscribers = new ConcurrentHashMap<>();

    private final JwtDecoder decoder;
    private final Converter<Jwt, AbstractAuthenticationToken> converter;
    private final RevokedSessions revokedSessions;
    private final JsonMapper mapper;
    private final Clock clock;

    public LiveSocketHandler(
            JwtDecoder decoder,
            Converter<Jwt, AbstractAuthenticationToken> converter,
            RevokedSessions revokedSessions,
            JsonMapper mapper,
            Clock clock) {
        this.decoder = decoder;
        this.converter = converter;
        this.revokedSessions = revokedSessions;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession socket) {
        waiting.put(socket.getId(), new Waiting(socket, clock.instant()));
    }

    @Override
    protected void handleTextMessage(WebSocketSession socket, TextMessage message) {
        if (subscribers.containsKey(socket.getId())) {
            return;
        }
        try {
            JsonNode request = mapper.readTree(message.getPayload());
            Jwt token = decoder.decode(request.path("token").asString(""));
            if (isRevoked(token)) {
                close(socket, CloseStatus.POLICY_VIOLATION);
                return;
            }
            Set<String> roles = converter.convert(token).getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .collect(Collectors.toSet());
            var safe = new ConcurrentWebSocketSessionDecorator(socket, SEND_TIME_LIMIT_MS, SEND_BUFFER_BYTES);
            subscribers.put(socket.getId(), new Subscriber(safe, token, roles));
            waiting.remove(socket.getId());
            send(safe, Map.of("type", "authenticated"));
        } catch (JwtException | JacksonException | IllegalArgumentException e) {
            close(socket, CloseStatus.POLICY_VIOLATION);
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession socket, CloseStatus status) {
        waiting.remove(socket.getId());
        subscribers.remove(socket.getId());
    }

    /** Sent once the change is committed. */
    @TransactionalEventListener
    public void on(SessionNotice notice) {
        subscribers.values().stream()
                .filter(subscriber -> subscriber.roles().contains(notice.role()))
                .filter(subscriber -> notice.subject() == null
                        || notice.subject().equals(subscriber.token().getSubject()))
                .forEach(subscriber -> {
                    if (expired(subscriber.token()) || isRevoked(subscriber.token())) {
                        close(subscriber.socket(), CloseStatus.POLICY_VIOLATION);
                    } else {
                        send(subscriber.socket(), notice.message());
                    }
                });
    }

    @Scheduled(fixedDelay = 5_000)
    void closeStale() {
        Instant limit = clock.instant().minus(AUTHENTICATION_TIME);
        waiting.values().stream()
                .filter(client -> client.since().isBefore(limit))
                .forEach(client -> close(client.socket(), CloseStatus.POLICY_VIOLATION));
        subscribers.values().stream()
                .filter(subscriber -> expired(subscriber.token()))
                .forEach(subscriber -> close(subscriber.socket(), CloseStatus.POLICY_VIOLATION));
    }

    private boolean expired(Jwt token) {
        return token.getExpiresAt() != null && !token.getExpiresAt().isAfter(clock.instant());
    }

    private boolean isRevoked(Jwt token) {
        return revokedSessions.isRevoked(token.getClaimAsString("sid"), token.getSubject(), token.getIssuedAt());
    }

    private void send(WebSocketSession socket, Map<String, Object> message) {
        try {
            socket.sendMessage(new TextMessage(mapper.writeValueAsString(message)));
        } catch (IOException | IllegalStateException e) {
            LOG.debug("WebSocket {} is gone", socket.getId(), e);
            close(socket, CloseStatus.SERVER_ERROR);
        }
    }

    private void close(WebSocketSession socket, CloseStatus status) {
        waiting.remove(socket.getId());
        subscribers.remove(socket.getId());
        try {
            socket.close(status);
        } catch (IOException e) {
            LOG.debug("WebSocket {} did not close", socket.getId(), e);
        }
    }
}
