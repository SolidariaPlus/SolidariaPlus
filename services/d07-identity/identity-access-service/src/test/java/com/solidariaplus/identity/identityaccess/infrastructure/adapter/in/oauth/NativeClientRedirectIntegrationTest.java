package com.solidariaplus.identity.identityaccess.infrastructure.adapter.in.oauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.solidariaplus.identity.identityaccess.ServiceIntegrationTest;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.test.web.servlet.MockMvc;

/** The service runs under {@code /auth}, so the redirects are checked with that context path. */
@SpringBootTest
@AutoConfigureMockMvc
class NativeClientRedirectIntegrationTest extends ServiceIntegrationTest {

    private static final String MOBILE_CALLBACK = "ec.solidariaplus.mobile:/oauth2/callback";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void theAuthorizationCodeGoesBackToTheAppSchemeWithoutTheContextPath() throws Exception {
        assertThat(authorize("openid offline_access")).startsWith(MOBILE_CALLBACK + "?code=");
    }

    @Test
    void anAuthorizationErrorGoesBackToTheAppSchemeToo() throws Exception {
        assertThat(authorize("openid not-a-scope")).startsWith(MOBILE_CALLBACK + "?error=invalid_scope");
    }

    @Test
    void anAnonymousRequestStillGoesToTheSignInPageUnderTheContextPath() throws Exception {
        assertThat(authorize("openid offline_access", new MockHttpSession())).endsWith("/auth/login");
    }

    private String authorize(String scope) throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(
                SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(UsernamePasswordAuthenticationToken.authenticated(
                        UUID.randomUUID().toString(), null, List.of())));
        return authorize(scope, session);
    }

    private String authorize(String scope, MockHttpSession session) throws Exception {
        return mockMvc.perform(get("/auth/oauth2/authorize")
                        .contextPath("/auth")
                        .session(session)
                        .accept(MediaType.TEXT_HTML)
                        .queryParam("response_type", "code")
                        .queryParam("client_id", "solidaria-mobile")
                        .queryParam("redirect_uri", MOBILE_CALLBACK)
                        .queryParam("scope", scope)
                        .queryParam("state", "state-1")
                        .queryParam("code_challenge", "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM")
                        .queryParam("code_challenge_method", "S256"))
                .andReturn()
                .getResponse()
                .getRedirectedUrl();
    }
}
