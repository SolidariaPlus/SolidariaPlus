package com.solidariaplus.identity.identityaccess.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.ui.ExtendedModelMap;

class LoginPageControllerTest {

    @Test
    void rootRedirectsToIdentityLoginInsteadOfTheWebClient() throws Exception {
        var mockMvc = MockMvcBuilders.standaloneSetup(
                        new LoginPageController("http://localhost:5173", new HttpSessionRequestCache()))
                .build();

        mockMvc.perform(get("/")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
    }

    @Test
    void directLoginStartsTheWebOAuthFlowWhenThereIsNoSavedRequest() {
        var controller = new LoginPageController("http://localhost:5173", new HttpSessionRequestCache());

        String result =
                controller.login(new MockHttpServletRequest(), new MockHttpServletResponse(), new ExtendedModelMap());

        assertThat(result).isEqualTo("redirect:http://localhost:5173/signin");
    }

    @Test
    void oauthLoginRendersTheFormWhenItsAuthorizationRequestIsSaved() {
        var requests = new HttpSessionRequestCache();
        var authorizationRequest = new MockHttpServletRequest("GET", "/oauth2/authorize");
        requests.saveRequest(authorizationRequest, new MockHttpServletResponse());
        var loginRequest = new MockHttpServletRequest("GET", "/login");
        loginRequest.setSession(authorizationRequest.getSession(false));
        var controller = new LoginPageController("http://localhost:5173", requests);

        String result = controller.login(loginRequest, new MockHttpServletResponse(), new ExtendedModelMap());

        assertThat(result).isEqualTo("login");
    }
}
