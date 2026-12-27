package com.solidariaplus.tellertreasury.tellertransactions.adapter.config;

import com.solidariaplus.security.SolidariaJwtAuthenticationConverter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.RevokedSessionPort;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SolidariaJwtAuthenticationConverter converter,
            ObjectProvider<RevokedSessionPort> revokedSessions)
            throws Exception {
        http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests.requestMatchers(
                                "/actuator/health/**", "/actuator/info", "/actuator/prometheus")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(
                        resourceServer -> resourceServer.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)));
        revokedSessions.ifAvailable(
                port -> http.addFilterAfter(new SessionRevocationFilter(port), BearerTokenAuthenticationFilter.class));
        return http.build();
    }
}
