package com.solidaria.savings.adapter.config;

import com.solidaria.savings.adapter.in.grpc.DualTokenServerInterceptor;
import com.solidaria.savings.application.port.output.RevokedSessionPort;
import com.solidaria.savings.contract.v1.CoreSavingsCommandServiceGrpc;
import com.solidaria.savings.contract.v1.CoreSavingsQueryServiceGrpc;
import com.solidariaplus.security.SolidariaJwtAuthenticationConverter;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.grpc.server.GlobalServerInterceptor;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ObjectProvider<JwtDecoder> jwtDecoderProvider,
            ObjectProvider<RevokedSessionPort> revokedSessions)
            throws Exception {
        JwtDecoder jwtDecoder = jwtDecoderProvider.getIfAvailable();
        RevokedSessionPort revoked = revokedSessions.getIfAvailable();
        http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests.requestMatchers(
                                "/actuator/health/**", "/actuator/info", "/actuator/prometheus")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(resourceServer -> {
                    if (jwtDecoder != null) {
                        resourceServer.jwt(jwt -> jwt.decoder(jwtDecoder)
                                .jwtAuthenticationConverter(new SolidariaJwtAuthenticationConverter()));
                    } else {
                        resourceServer.jwt(Customizer.withDefaults());
                    }
                });
        if (revoked != null) {
            // Built here, not exposed as a bean, so that it runs once and only inside this chain
            http.addFilterAfter(new SessionRevocationFilter(revoked), BearerTokenAuthenticationFilter.class);
        }
        return http.build();
    }

    @Bean
    @GlobalServerInterceptor
    DualTokenServerInterceptor dualTokenServerInterceptor(
            ObjectProvider<JwtDecoder> jwtDecoderProvider,
            ObjectProvider<RevokedSessionPort> revokedSessions,
            @Value("${solidaria.security.grpc.m2m-scope}") String requiredScope) {
        return new DualTokenServerInterceptor(
                jwtDecoderProvider.getIfAvailable(),
                requiredScope,
                revokedSessions.getIfAvailable(),
                // Called by background jobs, which act for no user; both are read-only
                Set.of(
                        CoreSavingsQueryServiceGrpc.getListClosingBalancesMethod()
                                .getFullMethodName(),
                        CoreSavingsCommandServiceGrpc.getGetMovementByIdempotencyKeyMethod()
                                .getFullMethodName()));
    }
}
