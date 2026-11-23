package com.caljoy.integration.api;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.json.JsonCompareMode.STRICT;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import com.caljoy.config.CaljoySecurityConfig;
import com.caljoy.controller.StreakChallengeController;
import com.caljoy.model.*;
import com.caljoy.model.enums.StreakChallengeStatus;
import com.caljoy.service.StreakChallengeService;

@WebMvcTest(StreakChallengeController.class)
@Import(CaljoySecurityConfig.class)
class StreakChallengeApiTest {
    @Autowired MockMvc mvc;
    @MockitoBean StreakChallengeService service;
    private static final String EXPECTED = """
        {"id":7,"startedAt":"2026-12-31","appLastActiveDate":null,"appStreakTarget":10,"status":"ONGOING","completedAt":null}
        """;
    @ParameterizedTest @ValueSource(strings = {"/streak-challenge", "/streak-challenge/history"})
    void readsRequireAuthenticationWithoutServiceCalls(String route) throws Exception {
        mvc.perform(get(route)).andExpect(status().isUnauthorized()); verifyNoInteractions(service);
    }
    @Test void activationRequiresAuthenticationWithoutServiceCalls() throws Exception {
        mvc.perform(put("/streak-challenge").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"appStreakTarget\":10}"))
            .andExpect(status().isUnauthorized()); verifyNoInteractions(service);
    }
    @Test void activationUsesPrincipalAndReturnsCreatedWithStrictSixFieldContract() throws Exception {
        when(service.newStreak(42L, 10L)).thenReturn(challenge());
        mvc.perform(put("/streak-challenge").with(csrf()).param("userId", "999").with(user(principal()))
            .contentType(MediaType.APPLICATION_JSON).content("{\"appStreakTarget\":10}"))
            .andExpect(status().isCreated()).andExpect(content().json(EXPECTED, STRICT));
        verify(service).newStreak(42L, 10L); verifyNoMoreInteractions(service);
    }
    @Test void currentChallengeUsesPrincipalAndDoesNotDiscloseUserFields() throws Exception {
        when(service.getStreakChallenge(42L)).thenReturn(challenge());
        mvc.perform(get("/streak-challenge").param("userId", "999").with(user(principal())))
            .andExpect(status().isOk()).andExpect(content().json(EXPECTED, STRICT));
        verify(service).getStreakChallenge(42L); verifyNoMoreInteractions(service);
    }
    @Test void noCurrentChallengeIsOkEmptyBody() throws Exception {
        when(service.getStreakChallenge(42L)).thenReturn(null);
        mvc.perform(get("/streak-challenge").with(user(principal())))
            .andExpect(status().isOk()).andExpect(content().string(""));
        verify(service).getStreakChallenge(42L);
    }
    @Test void historyRetainsServiceOrderAndStrictFieldMapping() throws Exception {
        StreakChallenge past = challenge(); past.setId(6L); past.setStartedAt(LocalDate.of(2026, 12, 1));
        past.setStatus(StreakChallengeStatus.COMPLETED); past.setCompletedAt(LocalDate.of(2026, 12, 10));
        past.setAppLastActiveDate(LocalDate.of(2026, 12, 10));
        when(service.getStreakChallenges(42L)).thenReturn(List.of(challenge(), past));
        mvc.perform(get("/streak-challenge/history").with(user(principal())))
            .andExpect(status().isOk()).andExpect(content().json("[" + EXPECTED + """
                ,{"id":6,"startedAt":"2026-12-01","appLastActiveDate":"2026-12-10","appStreakTarget":10,
                  "status":"COMPLETED","completedAt":"2026-12-10"}]
                """, STRICT));
        verify(service).getStreakChallenges(42L); verifyNoMoreInteractions(service);
    }
    @ParameterizedTest @ValueSource(strings = {"{}", "{\"appStreakTarget\":null}", "{\"appStreakTarget\":0}", "{\"appStreakTarget\":-1}", "{"})
    void invalidActivationIsRejectedBeforeService(String request) throws Exception {
        mvc.perform(put("/streak-challenge").with(csrf()).with(user(principal())).contentType(MediaType.APPLICATION_JSON).content(request))
            .andExpect(status().isBadRequest()); verifyNoInteractions(service);
    }
    @Test void unsupportedPositiveTargetRetainsServiceBadRequestStatus() throws Exception {
        when(service.newStreak(42L, 11L)).thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "No XP reward configured for a 11-day streak challenge."));
        mvc.perform(put("/streak-challenge").with(csrf()).with(user(principal())).contentType(MediaType.APPLICATION_JSON).content("{\"appStreakTarget\":11}"))
            .andExpect(status().isBadRequest()); verify(service).newStreak(42L, 11L);
    }
    @Test void activationRouteRequiresPut() throws Exception {
        mvc.perform(post("/streak-challenge").with(csrf()).with(user(principal())).contentType(MediaType.APPLICATION_JSON).content("{\"appStreakTarget\":10}"))
            .andExpect(status().isMethodNotAllowed()); verifyNoInteractions(service);
    }
    private static User principal() { User user = new User(); user.setId(42L); user.setEmail("streak@example.com"); user.setPassword("encoded"); return user; }
    private static StreakChallenge challenge() {
        StreakChallenge challenge = new StreakChallenge(); challenge.setId(7L); challenge.setUser(principal());
        challenge.setStartedAt(LocalDate.of(2026, 12, 31)); challenge.setAppStreakTarget(10L); challenge.setStatus(StreakChallengeStatus.ONGOING); return challenge;
    }
}
