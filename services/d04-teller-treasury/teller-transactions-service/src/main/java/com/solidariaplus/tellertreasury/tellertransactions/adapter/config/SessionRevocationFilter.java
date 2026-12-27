package com.solidariaplus.tellertreasury.tellertransactions.adapter.config;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.RevokedSessionPort;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/** Rejects the token of a revoked session before it expires (ADR-083). */
public class SessionRevocationFilter extends OncePerRequestFilter {

    private final RevokedSessionPort revokedSessions;

    public SessionRevocationFilter(RevokedSessionPort revokedSessions) {
        this.revokedSessions = revokedSessions;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token) {
            var jwt = token.getToken();
            if (revokedSessions.isRevoked(jwt.getClaimAsString("sid"), jwt.getSubject(), jwt.getIssuedAt())) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Session revoked");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
