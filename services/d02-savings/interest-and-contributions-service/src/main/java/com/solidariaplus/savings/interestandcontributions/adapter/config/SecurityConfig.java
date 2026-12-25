package com.solidariaplus.savings.interestandcontributions.adapter.config;

import com.solidariaplus.savings.interestandcontributions.adapter.in.grpc.DualTokenServerInterceptor;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RevokedSessionPort;
import com.solidariaplus.security.SolidariaJwtAuthenticationConverter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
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

    /** The CronJobs run without a web server. */
    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ObjectProvider<JwtDecoder> jwtDecoderProvider,
            ObjectProvider<RevokedSessionPort> revokedSessions)
            throws Exception {
        JwtDecoder jwtDecoder = jwtDecoderProvider.getIfAvailable();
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
        revokedSessions.ifAvailable(
                port -> http.addFilterAfter(new SessionRevocationFilter(port), BearerTokenAuthenticationFilter.class));
        return http.build();
    }

    @Bean
    @GlobalServerInterceptor
    DualTokenServerInterceptor dualTokenServerInterceptor(
            ObjectProvider<JwtDecoder> jwtDecoderProvider,
            ObjectProvider<RevokedSessionPort> revokedSessions,
            @Value("${solidaria.security.grpc.m2m-scope}") String requiredScope) {
        return new DualTokenServerInterceptor(
                jwtDecoderProvider.getIfAvailable(), requiredScope, revokedSessions.getIfAvailable());
    }
}
