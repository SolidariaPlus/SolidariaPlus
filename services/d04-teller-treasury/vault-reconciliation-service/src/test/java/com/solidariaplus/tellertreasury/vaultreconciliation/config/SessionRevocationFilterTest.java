package com.solidariaplus.tellertreasury.vaultreconciliation.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.solidariaplus.tellertreasury.vaultreconciliation.service.RevokedSessions;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class SessionRevocationFilterTest {

    private static final Instant ISSUED = Instant.parse("2026-12-30T12:00:00Z");

    private final RevokedSessions revoked = mock(RevokedSessions.class);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsARevokedSession() throws ServletException, IOException {
        authenticate();
        when(revoked.isRevoked("sid-1", "sub-1", ISSUED)).thenReturn(true);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        new SessionRevocationFilter(revoked).doFilter(new MockHttpServletRequest(), response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void letsALiveSessionThrough() throws ServletException, IOException {
        authenticate();
        MockFilterChain chain = new MockFilterChain();

        new SessionRevocationFilter(revoked)
                .doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull();
    }

    private static void authenticate() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "ES256")
                .subject("sub-1")
                .claim("sid", "sid-1")
                .issuedAt(ISSUED)
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}
