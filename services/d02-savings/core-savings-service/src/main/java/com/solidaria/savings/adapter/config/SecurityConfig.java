package com.solidaria.savings.adapter.config;

import com.solidaria.savings.adapter.in.grpc.DualTokenServerInterceptor;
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
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectProvider<JwtDecoder> jwtDecoderProvider)
            throws Exception {
        JwtDecoder jwtDecoder = jwtDecoderProvider.getIfAvailable();
        return http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests.requestMatchers(
                                "/actuator/health/**", "/actuator/info", "/actuator/prometheus")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(resourceServer -> {
                    if (jwtDecoder != null) {
                        resourceServer.jwt(jwt -> jwt.decoder(jwtDecoder));
                    } else {
                        resourceServer.jwt(Customizer.withDefaults());
                    }
                })
                .build();
    }

    @Bean
    @GlobalServerInterceptor
    DualTokenServerInterceptor dualTokenServerInterceptor(
            ObjectProvider<JwtDecoder> jwtDecoderProvider,
            @Value("${solidaria.security.grpc.m2m-scope}") String requiredScope) {
        return new DualTokenServerInterceptor(jwtDecoderProvider.getIfAvailable(), requiredScope);
    }
}
