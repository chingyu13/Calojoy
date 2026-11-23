package com.caljoy.integration.api;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.caljoy.config.CaljoySecurityConfig;
import com.caljoy.controller.CompetitionController;
import com.caljoy.model.User;
import com.caljoy.service.CompetitionService;

// curl -u must work, but no 401 may carry "WWW-Authenticate: Basic",
// or the browser shows its native sign-in popup over the React app.
@WebMvcTest(CompetitionController.class)
@Import({CaljoySecurityConfig.class, BasicAuthApiTest.Users.class})
class BasicAuthApiTest {

    @TestConfiguration
    static class Users {
        @Bean
        UserDetailsService userDetailsService() {
            return email -> {
                if (!email.equals("amy@example.com")) throw new UsernameNotFoundException(email);
                User user = new User();
                user.setId(42L);
                user.setEmail(email);
                user.setPassword("{noop}secret");
                return user;
            };
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CompetitionService competitionService;

    @ParameterizedTest
    @ValueSource(strings = {"application/json", "*/*"}) // what the SPA's fetch sends
    void unauthenticatedReturns401WithoutBasicChallenge(String accept) throws Exception {
        mockMvc.perform(get("/competition/current").header("Accept", accept))
            .andExpect(status().isUnauthorized())
            .andExpect(header().doesNotExist("WWW-Authenticate"));
    }

    @Test
    void wrongBasicPasswordReturns401WithoutBasicChallenge() throws Exception {
        mockMvc.perform(get("/competition/current").with(httpBasic("amy@example.com", "wrong")))
            .andExpect(status().isUnauthorized())
            .andExpect(header().doesNotExist("WWW-Authenticate"));
    }

    @Test
    void correctBasicCredentialsAreAccepted() throws Exception {
        mockMvc.perform(get("/competition/current").with(httpBasic("amy@example.com", "secret")))
            .andExpect(status().is2xxSuccessful());
    }
}
