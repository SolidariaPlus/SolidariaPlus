package com.solidariaplus.tellertreasury.vaultreconciliation.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/** Same origin only, unless origins are listed. */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final LiveSocketHandler handler;
    private final String path;
    private final String[] allowedOrigins;

    public WebSocketConfig(
            LiveSocketHandler handler,
            @Value("${solidaria.vault.websocket.path}") String path,
            @Value("${solidaria.vault.websocket.allowed-origins:}") String[] allowedOrigins) {
        this.handler = handler;
        this.path = path;
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        var registration = registry.addHandler(handler, path);
        if (allowedOrigins.length > 0) {
            registration.setAllowedOriginPatterns(allowedOrigins);
        }
    }
}
