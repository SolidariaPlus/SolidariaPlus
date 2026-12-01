package com.solidariaplus.membership.membermanagement.infrastructure.security;

import com.solidariaplus.security.SolidariaJwtAuthenticationConverter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfFilter;

/**
 * Bearer tokens of MS-17 are required on every request except health and metrics. The permission of
 * each operation is checked on the resolvers with {@code @PreAuthorize}.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, SolidariaJwtAuthenticationConverter converter)
            throws Exception {
        return http
                // CSRF abuses credentials that the browser attaches by itself. This service has no cookies:
                // it is stateless and authenticates with a bearer token, so only a request that carries a
                // cookie can be forged and only that kind of request is checked.
                .csrf(csrf -> csrf.requireCsrfProtectionMatcher(SecurityConfig::isUnsafeCookieRequest))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests.requestMatchers(
                                "/actuator/health/**", "/actuator/info", "/actuator/prometheus", "/graphiql/**")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(server -> server.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
                .build();
    }

    private static boolean isUnsafeCookieRequest(HttpServletRequest request) {
        return CsrfFilter.DEFAULT_CSRF_MATCHER.matches(request) && request.getCookies() != null;
    }
}
