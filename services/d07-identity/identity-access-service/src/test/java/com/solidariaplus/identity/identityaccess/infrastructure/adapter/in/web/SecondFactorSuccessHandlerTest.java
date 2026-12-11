package com.solidariaplus.identity.identityaccess.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.solidariaplus.identity.identityaccess.application.port.in.SecondFactorUseCase;
import com.solidariaplus.identity.identityaccess.domain.model.vo.SecondFactor;
import com.solidariaplus.identity.identityaccess.domain.model.vo.SubjectId;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.ui.ExtendedModelMap;

class SecondFactorSuccessHandlerTest {

    private final HttpSessionRequestCache requests = new HttpSessionRequestCache();
    private final SecondFactorSuccessHandler handler =
            new SecondFactorSuccessHandler(mock(SecondFactorUseCase.class), requests);

    @Test
    void completesMfaBackToTheSavedOAuthRequest() {
        var authorizationRequest = new MockHttpServletRequest("GET", "/oauth2/authorize");
        authorizationRequest.setScheme("https");
        authorizationRequest.setServerName("identity.solidaria.test");
        authorizationRequest.setServerPort(443);
        authorizationRequest.setQueryString("client_id=solidaria-web");
        var response = new MockHttpServletResponse();
        requests.saveRequest(authorizationRequest, response);
        var mfaRequest = new MockHttpServletRequest("POST", "/mfa");
        mfaRequest.setSession(authorizationRequest.getSession(false));
        SignInSession.begin(mfaRequest.getSession(), authenticatedPasswordStep(), SecondFactor.VERIFY, null);
        var pending = SignInSession.pending(mfaRequest).orElseThrow();

        String target = handler.complete(mfaRequest, new MockHttpServletResponse(), pending);

        assertThat(target).contains("/oauth2/authorize?client_id=solidaria-web");
    }

    @Test
    void validMfaReturnsToTheOAuthRequestSavedBeforePasswordAuthentication() throws Exception {
        var requests = new HttpSessionRequestCache();
        var secondFactor = mock(SecondFactorUseCase.class);
        when(secondFactor.requirementOf(any(SubjectId.class))).thenReturn(SecondFactor.VERIFY);
        var handler = new SecondFactorSuccessHandler(secondFactor, requests);
        var subject = UUID.randomUUID().toString();
        var authorizationRequest = new MockHttpServletRequest("GET", "/oauth2/authorize");
        authorizationRequest.setScheme("http");
        authorizationRequest.setServerName("localhost");
        authorizationRequest.setServerPort(8097);
        authorizationRequest.setQueryString("client_id=solidaria-web");
        requests.saveRequest(authorizationRequest, new MockHttpServletResponse());

        var passwordRequest = new MockHttpServletRequest("POST", "/login");
        passwordRequest.setSession(authorizationRequest.getSession(false));
        var passwordResponse = new MockHttpServletResponse();
        handler.onAuthenticationSuccess(passwordRequest, passwordResponse, authenticated(subject));

        var mfaRequest = new MockHttpServletRequest("POST", "/mfa");
        mfaRequest.setSession(passwordRequest.getSession(false));
        requests.removeRequest(mfaRequest, new MockHttpServletResponse());
        String destination = new MfaController(secondFactor, handler)
                .submit("123456", mfaRequest, new MockHttpServletResponse(), new ExtendedModelMap());

        assertThat(passwordResponse.getRedirectedUrl()).isEqualTo("/mfa");
        URI target = URI.create(destination.substring("redirect:".length()));
        assertThat(target.getPath()).isEqualTo("/oauth2/authorize");
        assertThat(target.getQuery()).contains("client_id=solidaria-web");
    }

    @Test
    void fallsBackToRootWhenNoOAuthRequestWasSaved() {
        var request = new MockHttpServletRequest();
        SignInSession.begin(request.getSession(), authenticatedPasswordStep(), SecondFactor.VERIFY, null);
        String target = handler.complete(
                request,
                new MockHttpServletResponse(),
                SignInSession.pending(request).orElseThrow());

        assertThat(target).isEqualTo("/");
    }

    @Test
    void fallsBackToSessionStoredRedirectUriWhenRequestCacheIsEmpty() throws Exception {
        var requests = new HttpSessionRequestCache();
        var secondFactor = mock(SecondFactorUseCase.class);
        when(secondFactor.requirementOf(any(SubjectId.class))).thenReturn(SecondFactor.VERIFY);
        var handler = new SecondFactorSuccessHandler(secondFactor, requests);
        var subject = UUID.randomUUID().toString();
        String oauthRedirectUri = "http://localhost:5173/callback?client_id=solidaria-web&state=abc";

        // Simulate LoginPageController storing redirect URI in session
        var loginRequest = new MockHttpServletRequest("GET", "/login");
        var loginResponse = new MockHttpServletResponse();
        loginRequest
                .getSession(true)
                .setAttribute(SecondFactorSuccessHandler.class.getName() + ".redirectUri", oauthRedirectUri);

        // Password authentication success - MFA challenge initiated
        var passwordRequest = new MockHttpServletRequest("POST", "/login");
        passwordRequest.setSession(loginRequest.getSession(false));
        var passwordResponse = new MockHttpServletResponse();
        handler.onAuthenticationSuccess(passwordRequest, passwordResponse, authenticated(subject));

        // MFA verification - RequestCache is empty (e.g., different filter chain), but session has backup
        var mfaRequest = new MockHttpServletRequest("POST", "/mfa");
        mfaRequest.setSession(passwordRequest.getSession(false));
        requests.removeRequest(mfaRequest, new MockHttpServletResponse()); // Clear RequestCache
        var pending = SignInSession.pending(mfaRequest).orElseThrow();
        // pending.redirectUrl() is null because RequestCache was empty when MFA challenge started

        String target = handler.complete(mfaRequest, new MockHttpServletResponse(), pending);

        assertThat(target).isEqualTo(oauthRedirectUri);
    }

    @Test
    void stripsSensitiveQueryParametersFromDiagnosticTarget() {
        assertThat(SecondFactorSuccessHandler.safeTarget(
                        "http://localhost:8097/oauth2/authorize?code=secret&state=secret"))
                .isEqualTo("http://localhost:8097/oauth2/authorize");
    }

    private static UsernamePasswordAuthenticationToken authenticatedPasswordStep() {
        return UsernamePasswordAuthenticationToken.authenticated("subject", null, List.of());
    }

    private static UsernamePasswordAuthenticationToken authenticated(String subject) {
        return UsernamePasswordAuthenticationToken.authenticated(subject, null, List.of());
    }
}
