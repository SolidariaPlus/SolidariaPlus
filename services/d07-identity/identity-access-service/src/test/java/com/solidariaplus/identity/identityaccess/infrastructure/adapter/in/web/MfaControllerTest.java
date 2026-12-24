package com.solidariaplus.identity.identityaccess.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.solidariaplus.identity.identityaccess.application.port.in.SecondFactorUseCase;
import com.solidariaplus.identity.identityaccess.domain.exception.DomainException;
import com.solidariaplus.identity.identityaccess.domain.exception.ErrorCode;
import com.solidariaplus.identity.identityaccess.domain.model.vo.SecondFactor;
import com.solidariaplus.identity.identityaccess.domain.model.vo.SubjectId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.ui.ExtendedModelMap;

class MfaControllerTest {

    @Test
    void rejectedTotpKeepsTheUserOnMfaAndReturnsUnauthorized() throws Exception {
        SecondFactorUseCase secondFactor = mock(SecondFactorUseCase.class);
        SecondFactorSuccessHandler signIn = mock(SecondFactorSuccessHandler.class);
        doThrow(new DomainException(ErrorCode.AUTH_MFA_REQUIRED))
                .when(secondFactor)
                .verify(any(SubjectId.class), eq("123456"));
        MockHttpSession session = new MockHttpSession();
        SignInSession.begin(
                session,
                UsernamePasswordAuthenticationToken.authenticated(
                        UUID.randomUUID().toString(), null, List.of()),
                SecondFactor.VERIFY,
                null);

        var request = new MockHttpServletRequest();
        request.setSession(session);
        var response = new MockHttpServletResponse();
        var model = new ExtendedModelMap();

        String view = new MfaController(secondFactor, signIn).submit("123456", request, response, model);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(view).isEqualTo("mfa");
        assertThat(model.getAttribute("error")).isEqualTo(ErrorCode.AUTH_MFA_REQUIRED.name());
        verifyNoInteractions(signIn);
    }
}
