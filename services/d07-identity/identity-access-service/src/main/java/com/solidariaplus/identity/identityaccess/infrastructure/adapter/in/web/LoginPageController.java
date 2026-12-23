package com.solidariaplus.identity.identityaccess.infrastructure.adapter.in.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.util.UriComponentsBuilder;

@Controller
class LoginPageController {
    private static final Logger LOGGER = LoggerFactory.getLogger(LoginPageController.class);
    private static final String SESSION_REDIRECT_URI_KEY = SecondFactorSuccessHandler.class.getName() + ".redirectUri";
    static final String LOCKED = "locked";
    static final String CREDENTIALS = "credentials";

    private final String webSignInUrl;
    private final RequestCache requests;

    LoginPageController(@Value("${solidaria.clients.web-origin}") String webOrigin, RequestCache requests) {
        this.webSignInUrl = UriComponentsBuilder.fromUriString(webOrigin)
                .pathSegment("signin")
                .build()
                .toUriString();
        this.requests = requests;
    }

    @GetMapping("/")
    String root() {
        return "redirect:/login";
    }

    @GetMapping("/login")
    String login(HttpServletRequest request, HttpServletResponse response, Model model) {
        boolean failed = request.getParameterMap().containsKey("error");
        boolean activated = request.getParameterMap().containsKey("activated");
        SavedRequest saved = requests.getRequest(request, response);
        String savedRequest =
                Optional.ofNullable(saved).map(SavedRequest::getRedirectUrl).orElse(null);

        // Option 3: Store redirect URI in session as backup for MFA flow
        if (savedRequest != null) {
            HttpSession session = request.getSession(true);
            session.setAttribute(SESSION_REDIRECT_URI_KEY, savedRequest);
            LOGGER.debug(
                    "event=login_redirect_uri_stored redirectUri={}",
                    SecondFactorSuccessHandler.safeTarget(savedRequest));
        }

        if (!failed && !activated && savedRequest == null) {
            LOGGER.info("event=login_page outcome=web_signin_redirect reason=no_saved_oauth_request");
            return "redirect:" + webSignInUrl;
        }
        String error = failed ? (LOCKED.equals(request.getParameter("error")) ? LOCKED : CREDENTIALS) : null;
        LOGGER.info(
                "event=login_page outcome=identity_login_rendered savedOAuthRequest={} loginError={} activated={}",
                savedRequest != null,
                error,
                activated);
        model.addAttribute("loginError", error);
        model.addAttribute("activated", activated);
        return "login";
    }
}
