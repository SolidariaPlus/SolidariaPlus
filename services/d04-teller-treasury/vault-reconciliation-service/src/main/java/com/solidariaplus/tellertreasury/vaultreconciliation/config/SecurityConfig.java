package com.solidariaplus.tellertreasury.vaultreconciliation.config;

import com.solidariaplus.security.SolidariaJwtAuthenticationConverter;
import com.solidariaplus.tellertreasury.vaultreconciliation.service.RevokedSessions;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfFilter;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SolidariaJwtAuthenticationConverter converter,
            RevokedSessions revokedSessions,
            @Value("${solidaria.vault.websocket.path}") String webSocketPath)
            throws Exception {
        http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.requireCsrfProtectionMatcher(SecurityConfig::isUnsafeCookieRequest))
                .authorizeHttpRequests(requests -> requests.requestMatchers(
                                "/actuator/health/**", "/actuator/info", "/actuator/prometheus")
                        .permitAll()
                        // The handshake carries no token; the socket authenticates with its first message
                        .requestMatchers(HttpMethod.GET, webSocketPath)
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(
                        resourceServer -> resourceServer.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
                .addFilterAfter(new SessionRevocationFilter(revokedSessions), BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    private static boolean isUnsafeCookieRequest(HttpServletRequest request) {
        return CsrfFilter.DEFAULT_CSRF_MATCHER.matches(request) && request.getCookies() != null;
    }
}
