package com.caljoy.integration.api;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.caljoy.config.CaljoySecurityConfig;
import com.caljoy.controller.QuestController;
import com.caljoy.dto.QuestResponse;
import com.caljoy.model.User;
import com.caljoy.model.enums.QuestAction;
import com.caljoy.service.QuestService;

// NF02 (CSRF on a state-changing route) and NF03 (a lost lock race is a 409)
@WebMvcTest(QuestController.class)
@Import({CaljoySecurityConfig.class, QuestApiTest.Users.class})
class QuestApiTest {

    @TestConfiguration
    static class Users {
        @Bean
        UserDetailsService userDetailsService() {
            return email -> {
                if (!email.equals("amy@example.com")) throw new UsernameNotFoundException(email);
                return principal();
            };
        }
    }

    @Autowired MockMvc mvc;
    @MockitoBean QuestService service;

    @Test
    void sessionClaimWithoutCsrfTokenIsForbiddenAndNeverReachesTheService() throws Exception {
        mvc.perform(post("/quests/5/claim").with(user(principal())))
            .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void sessionClaimWithAWrongCsrfTokenIsForbidden() throws Exception {
        mvc.perform(post("/quests/5/claim").with(csrf().useInvalidToken()).with(user(principal())))
            .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    // Only Basic credentials skip the token; any other Authorization header does not.
    @Test
    void nonBasicAuthorizationHeaderStillNeedsTheCsrfToken() throws Exception {
        mvc.perform(post("/quests/5/claim").header("Authorization", "Bearer abc").with(user(principal())))
            .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void sessionClaimWithCsrfTokenSucceeds() throws Exception {
        when(service.claim(42L, 5L)).thenReturn(quest());
        mvc.perform(post("/quests/5/claim").with(csrf()).with(user(principal())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(5));
        verify(service).claim(42L, 5L);
    }

    // curl -u carries its own credentials, which another site cannot make a browser send
    @Test
    void basicAuthClaimNeedsNoCsrfToken() throws Exception {
        when(service.claim(42L, 5L)).thenReturn(quest());
        mvc.perform(post("/quests/5/claim").with(httpBasic("amy@example.com", "secret")))
            .andExpect(status().isOk());
        verify(service).claim(42L, 5L);
    }

    @Test
    void wrongBasicPasswordIsStillRejected() throws Exception {
        mvc.perform(post("/quests/5/claim").with(httpBasic("amy@example.com", "wrong")))
            .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void claimThatTimesOutWaitingForTheRowLockIsAConflictNotAServerError() throws Exception {
        when(service.claim(42L, 5L)).thenThrow(new PessimisticLockingFailureException("lock timeout"));
        mvc.perform(post("/quests/5/claim").with(csrf()).with(user(principal())))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.error").isNotEmpty());
    }

    private static QuestResponse quest() {
        LocalDateTime now = LocalDateTime.of(2026, 11, 5, 9, 0);
        return new QuestResponse(5L, QuestAction.OPEN_APP, 5.0, now, now.plusMinutes(30), null, null);
    }

    private static User principal() {
        User user = new User();
        user.setId(42L);
        user.setEmail("amy@example.com");
        user.setPassword("{noop}secret");
        return user;
    }
}
