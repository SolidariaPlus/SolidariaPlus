package com.solidariaplus.identity.identityaccess.infrastructure.adapter.in.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.solidariaplus.identity.identityaccess.application.port.in.RevokeSessionsUseCase;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.jwt.Jwt;

class SessionControllerTest {

    @Test
    void currentSessionLogoutInvalidatesTheBrowserSessionAndClearsRefreshCookie() {
        var controller = new SessionController(mock(RevokeSessionsUseCase.class));
        var request = new MockHttpServletRequest();
        var session = new MockHttpSession();
        request.setSession(session);
        var response = new MockHttpServletResponse();
        Jwt caller = Jwt.withTokenValue("access-token")
                .header("alg", "none")
                .subject(UUID.randomUUID().toString())
                .claim("sid", UUID.randomUUID().toString())
                .build();

        controller.endCurrentSession(caller, request, response);

        assertThat(session.isInvalid()).isTrue();
        assertThat(response.getHeader("Set-Cookie"))
                .contains("__Host-refresh=;")
                .contains("Max-Age=0");
    }
}
