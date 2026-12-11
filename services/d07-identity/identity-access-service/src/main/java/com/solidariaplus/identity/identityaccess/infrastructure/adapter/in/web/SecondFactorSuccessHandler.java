package com.solidariaplus.identity.identityaccess.infrastructure.adapter.in.web;

import com.solidariaplus.identity.identityaccess.application.port.in.SecondFactorUseCase;
import com.solidariaplus.identity.identityaccess.domain.model.vo.SecondFactor;
import com.solidariaplus.identity.identityaccess.domain.model.vo.SubjectId;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.stereotype.Component;

@Component
class SecondFactorSuccessHandler implements AuthenticationSuccessHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(SecondFactorSuccessHandler.class);
    private static final String SESSION_REDIRECT_URI_KEY = SecondFactorSuccessHandler.class.getName() + ".redirectUri";

    private final SecondFactorUseCase secondFactor;
    private final AuthenticationSuccessHandler withoutSecondFactor =
            new SavedRequestAwareAuthenticationSuccessHandler();
    private final SecurityContextRepository contexts = new HttpSessionSecurityContextRepository();
    private final RequestCache requests;
    private final RedirectStrategy redirects = new DefaultRedirectStrategy();

    SecondFactorSuccessHandler(SecondFactorUseCase secondFactor, RequestCache requests) {
        this.secondFactor = secondFactor;
        this.requests = requests;
    }

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException, ServletException {
        SecondFactor required = secondFactor.requirementOf(new SubjectId(UUID.fromString(authentication.getName())));
        if (required == SecondFactor.NONE) {
            withoutSecondFactor.onAuthenticationSuccess(request, response, authentication);
            return;
        }
        String redirectUrl = Optional.ofNullable(requests.getRequest(request, response))
                .map(SavedRequest::getRedirectUrl)
                .orElse(null);
        SignInSession.Pending pending =
                SignInSession.begin(request.getSession(), authentication, required, redirectUrl);

        // Option 3: Also store the redirect URI in session as a backup
        if (redirectUrl != null) {
            request.getSession().setAttribute(SESSION_REDIRECT_URI_KEY, redirectUrl);
            LOGGER.debug(
                    "event=mfa_redirect_uri_stored flowId={} redirectUri={}",
                    pending.flowId(),
                    safeTarget(redirectUrl));
        } else {
            LOGGER.debug("event=mfa_redirect_uri_missing flowId={}", pending.flowId());
        }

        LOGGER.info(
                "event=mfa_challenge flowId={} factor={} savedOAuthRequest={} returnTarget={}",
                pending.flowId(),
                required,
                redirectUrl != null,
                safeTarget(redirectUrl));
        SecurityContextHolder.clearContext();
        contexts.saveContext(SecurityContextHolder.createEmptyContext(), request, response);
        redirects.sendRedirect(request, response, "/mfa");
    }

    String complete(HttpServletRequest request, HttpServletResponse response, SignInSession.Pending pending) {
        // Keeps the password factor and adds the TOTP factor; the ID token auth_time is the latest of both.
        List<GrantedAuthority> factors = Stream.concat(
                        pending.authentication().getAuthorities().stream(),
                        Stream.of(FactorGrantedAuthority.fromAuthority(SignInSession.SECOND_FACTOR_AUTHORITY)))
                .toList();
        Authentication authenticated = UsernamePasswordAuthenticationToken.authenticated(
                pending.authentication().getName(), null, factors);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authenticated);
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);

        String target = pending.redirectUrl();
        String targetSource = "pending";
        if (target == null) {
            target = Optional.ofNullable(requests.getRequest(request, response))
                    .map(SavedRequest::getRedirectUrl)
                    .orElse(null);
            targetSource = target == null ? "request_cache" : "request_cache";
        }
        // Option 3: Fallback to session-stored redirect URI
        if (target == null) {
            HttpSession session = request.getSession(false);
            if (session != null) {
                target = (String) session.getAttribute(SESSION_REDIRECT_URI_KEY);
                if (target != null) {
                    targetSource = "session_backup";
                    LOGGER.debug(
                            "event=mfa_redirect_uri_recovered flowId={} redirectUri={}",
                            pending.flowId(),
                            safeTarget(target));
                }
            }
        }
        if (target == null) {
            target = "/";
            targetSource = "identity_root_fallback";
        }
        LOGGER.info(
                "event=mfa_completed flowId={} returnTargetSource={} returnTarget={} securityContextSaved=true",
                pending.flowId(),
                targetSource,
                safeTarget(target));

        // Clean up the session backup
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(SESSION_REDIRECT_URI_KEY);
        }

        requests.removeRequest(request, response);
        return target;
    }

    static String safeTarget(String target) {
        if (target == null) {
            return "none";
        }
        try {
            URI uri = URI.create(target);
            StringBuilder safe = new StringBuilder();
            if (uri.getScheme() != null) {
                safe.append(uri.getScheme()).append("://");
            }
            if (uri.getHost() != null) {
                safe.append(uri.getHost());
                if (uri.getPort() >= 0) {
                    safe.append(':').append(uri.getPort());
                }
            }
            String path = uri.getRawPath();
            safe.append(path == null || path.isEmpty() ? "/" : path);
            // The result is logged and derives from the request: no line break may forge an entry.
            return safe.toString().replace('\n', '_').replace('\r', '_');
        } catch (IllegalArgumentException e) {
            return "invalid";
        }
    }
}
