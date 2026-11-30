package com.solidariaplus.identity.identityaccess.infrastructure.adapter.in.rest;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
class ApiSecurityConfig {

    @Bean
    @Order(2)
    SecurityFilterChain apiFilterChain(HttpSecurity http, CorsConfigurationSource apiCorsConfigurationSource)
            throws Exception {
        http.securityMatcher("/members/**", "/staff/**", "/sessions/**")
                .cors(cors -> cors.configurationSource(apiCorsConfigurationSource))
                .authorizeHttpRequests(requests -> requests.requestMatchers(
                                HttpMethod.POST, "/members/*/activation-codes", "/members/by-number/*/activation-codes")
                        .hasRole("TELLER")
                        .requestMatchers(HttpMethod.POST, "/staff/authenticator-resets")
                        .access(AuthorizationManagers.allOf(
                                AuthorityAuthorizationManager.hasRole("BOARD"),
                                AuthorityAuthorizationManager.hasAnyAuthority("FN_PRESIDENT", "FN_COMPLIANCE")))
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(server -> server.jwt(jwt -> jwt.jwtAuthenticationConverter(authentication())))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // CSRF abuses credentials the browser attaches by itself. Requests without cookies carry none,
                // and the resource server already exempts bearer-token requests.
                .csrf(csrf -> csrf.requireCsrfProtectionMatcher(ApiSecurityConfig::isUnsafeCookieRequest));
        return http.build();
    }

    private static boolean isUnsafeCookieRequest(HttpServletRequest request) {
        return CsrfFilter.DEFAULT_CSRF_MATCHER.matches(request) && request.getCookies() != null;
    }

    @Bean
    CorsConfigurationSource apiCorsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of("http://localhost:5173"));
        config.setAllowedMethods(Arrays.asList("GET", "POST", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(Arrays.asList("Authorization", "Content-Type", "X-Requested-With"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    private static JwtAuthenticationConverter authentication() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(ApiSecurityConfig::authorities);
        return converter;
    }

    private static Collection<GrantedAuthority> authorities(Jwt jwt) {
        return Stream.concat(claim(jwt, "roles", "ROLE_"), claim(jwt, "fn", "FN_"))
                .<GrantedAuthority>map(SimpleGrantedAuthority::new)
                .toList();
    }

    private static Stream<String> claim(Jwt jwt, String name, String prefix) {
        List<String> values = jwt.getClaimAsStringList(name);
        return values == null ? Stream.empty() : values.stream().map(value -> prefix + value);
    }
}
