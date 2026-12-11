package com.solidariaplus.identity.identityaccess.infrastructure.adapter.in.oauth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import java.io.IOException;
import java.util.regex.Pattern;
import org.jspecify.annotations.NullMarked;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Keeps the redirect URI of a native client as it was registered (RFC 8252 §7.1, one slash after the
 * scheme). Spring Security only treats {@code scheme://} as absolute, so under a context path it sends
 * {@code /authec.solidariaplus.mobile:/oauth2/callback} and the browser never returns to the app.
 */
@NullMarked
class NativeClientRedirectFilter extends OncePerRequestFilter {

    /** A URI scheme; a path of this service always starts with a slash after the context path. */
    private static final Pattern SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*:.*");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String contextPath = request.getContextPath();
        chain.doFilter(request, new HttpServletResponseWrapper(response) {
            @Override
            public void sendRedirect(String location) throws IOException {
                super.sendRedirect(withoutContextPath(location, contextPath));
            }
        });
    }

    private static String withoutContextPath(String location, String contextPath) {
        if (contextPath.isEmpty() || !location.startsWith(contextPath)) {
            return location;
        }
        String rest = location.substring(contextPath.length());
        return SCHEME.matcher(rest).matches() ? rest : location;
    }
}
