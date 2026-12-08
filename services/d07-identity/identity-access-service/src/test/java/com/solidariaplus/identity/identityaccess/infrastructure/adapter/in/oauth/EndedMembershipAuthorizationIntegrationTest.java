package com.solidariaplus.identity.identityaccess.infrastructure.adapter.in.oauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.solidariaplus.identity.identityaccess.ServiceIntegrationTest;
import com.solidariaplus.identity.identityaccess.application.port.in.EndMembershipUseCase;
import com.solidariaplus.identity.identityaccess.application.port.in.RegisterMemberUseCase;
import com.solidariaplus.identity.identityaccess.domain.model.vo.MemberId;
import com.solidariaplus.identity.identityaccess.domain.model.vo.MemberNumber;
import com.solidariaplus.identity.identityaccess.domain.repository.MemberAccountRepository;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
class EndedMembershipAuthorizationIntegrationTest extends ServiceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RegisterMemberUseCase registrations;

    @Autowired
    private EndMembershipUseCase endings;

    @Autowired
    private MemberAccountRepository accounts;

    @Test
    void theSignInSessionOfAnEndedMembershipCannotAuthorizeAgain() throws Exception {
        MemberId memberId = new MemberId(UUID.randomUUID());
        MemberNumber number =
                new MemberNumber(String.valueOf(ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999)));
        registrations.register(new RegisterMemberUseCase.Command(UUID.randomUUID(), memberId, number));
        String subject =
                accounts.findById(memberId).orElseThrow().getSub().value().toString();
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(
                SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(UsernamePasswordAuthenticationToken.authenticated(subject, null, List.of())));

        assertThat(authorize(session)).startsWith("http://localhost/callback?code=");

        endings.end(new EndMembershipUseCase.Command(UUID.randomUUID(), memberId));

        assertThat(authorize(session)).endsWith("/login");
        assertThat(session.isInvalid()).isTrue();
    }

    private String authorize(MockHttpSession session) throws Exception {
        return mockMvc.perform(get("/oauth2/authorize")
                        .session(session)
                        .accept(MediaType.TEXT_HTML)
                        .queryParam("response_type", "code")
                        .queryParam("client_id", "solidaria-web")
                        .queryParam("redirect_uri", "http://localhost/callback")
                        .queryParam("scope", "openid offline_access")
                        .queryParam("state", "state-1")
                        .queryParam("code_challenge", "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM")
                        .queryParam("code_challenge_method", "S256"))
                .andReturn()
                .getResponse()
                .getRedirectedUrl();
    }
}
