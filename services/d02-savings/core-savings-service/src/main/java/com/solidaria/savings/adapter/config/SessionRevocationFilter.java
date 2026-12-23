package com.solidaria.savings.adapter.config;

import com.solidaria.savings.application.port.output.RevokedSessionPort;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rejects a request whose token belongs to a revoked session (claim {@code sid}) before the token expires (ADR-083).
 * The revoked ids are kept by each pod from the {@code SessionRevoked} events, so a revocation takes effect here
 * within seconds.
 */
public class SessionRevocationFilter extends OncePerRequestFilter {

    private final RevokedSessionPort revokedSessions;

    public SessionRevocationFilter(RevokedSessionPort revokedSessions) {
        this.revokedSessions = revokedSessions;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token) {
            var jwt = token.getToken();
            if (revokedSessions.isRevoked(jwt.getClaimAsString("sid"), jwt.getSubject(), jwt.getIssuedAt())) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Session revoked");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
