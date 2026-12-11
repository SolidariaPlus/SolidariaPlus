package com.solidariaplus.membership.smartkyconboarding.infrastructure.security;

import com.solidariaplus.membership.smartkyconboarding.application.port.input.RevokeSessionUseCase;
import com.solidariaplus.membership.smartkyconboarding.application.service.RevokeSessionService;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.CurrentActorPort;
import com.solidariaplus.membership.smartkyconboarding.domain.port.output.SessionRevocationPort;
import com.solidariaplus.security.SolidariaJwtAuthenticationConverter;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain solidariaApiFilterChain(HttpSecurity http, SolidariaJwtAuthenticationConverter converter)
            throws Exception {
        return http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health/**", "/actuator/info")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(
                        resourceServer -> resourceServer.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
                .build();
    }

    @Bean
    SessionRevocationPort sessionRevocationPort(
            DynamoDbClient dynamoDbClient,
            @Value("${app.security.revocation-table:smart-kyc-onboarding-session-revocations}") String tableName) {
        return new DynamoDbSessionRevocationAdapter(dynamoDbClient, tableName);
    }

    @Bean
    SessionRevocationJwtValidator sessionRevocationJwtValidator(SessionRevocationPort revocations) {
        return new SessionRevocationJwtValidator(revocations);
    }

    @Bean
    RevokeSessionUseCase revokeSessionUseCase(SessionRevocationPort revocations) {
        return new RevokeSessionService(revocations);
    }

    @Bean
    CurrentActorPort currentActorPort() {
        return new CurrentActorPort() {
            @Override
            public Optional<String> actorSub() {
                return jwtAuthentication().map(JwtAuthenticationToken::getName);
            }

            @Override
            public Optional<String> actorRole() {
                return jwtAuthentication()
                        .flatMap(authentication -> authentication.getAuthorities().stream()
                                .map(authority -> authority.getAuthority())
                                .filter(authority -> authority.startsWith("ROLE_"))
                                .map(authority -> authority.substring("ROLE_".length()))
                                .filter(role -> role.equals("TELLER")
                                        || role.equals("BOARD")
                                        || role.equals("EXTERNAL_CONSULTANT")
                                        || role.equals("SUPERVISOR"))
                                .findFirst());
            }
        };
    }

    private static Optional<JwtAuthenticationToken> jwtAuthentication() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt) {
            return Optional.of(jwt);
        }
        return Optional.empty();
    }
}
