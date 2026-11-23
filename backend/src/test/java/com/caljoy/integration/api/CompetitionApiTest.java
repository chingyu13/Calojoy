package com.caljoy.integration.api;

import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.caljoy.config.CaljoySecurityConfig;
import com.caljoy.controller.CompetitionController;
import com.caljoy.dto.CurrentGroupMemberResponse;
import com.caljoy.dto.CurrentGroupResponse;
import com.caljoy.model.User;
import com.caljoy.service.CompetitionService;

@WebMvcTest(CompetitionController.class)
@Import(CaljoySecurityConfig.class)
class CompetitionApiTest {

    private static final Long CURRENT_USER_ID = 42L;
    private static final LocalDateTime WEEK_START_AT =
        LocalDateTime.of(2026, 9, 14, 0, 0);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CompetitionService competitionService;

    @Test
    void unauthenticatedCurrentCompetitionReturnsUnauthorized() throws Exception {
        mockMvc.perform(get("/competition/current"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(competitionService);
    }

    @Test
    void currentCompetitionUsesPrincipalAndReturnsOnlyCompetitionFields()
            throws Exception {
        CurrentGroupResponse response = new CurrentGroupResponse(
            77L,
            WEEK_START_AT,
            List.of(
                new CurrentGroupMemberResponse(42L, "Current User", 2, 15.5),
                new CurrentGroupMemberResponse(73L, "Other User", 3, 0.0)
            )
        );
        when(competitionService.getCurrentGroup(CURRENT_USER_ID))
            .thenReturn(response);

        mockMvc.perform(get("/competition/current")
                .accept(MediaType.APPLICATION_JSON)
                .with(user(currentUser())))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$", aMapWithSize(3)))
            .andExpect(jsonPath("$.groupId").value(77))
            .andExpect(jsonPath("$.weekStartAt").value("2026-09-14T00:00:00"))
            .andExpect(jsonPath("$.members", hasSize(2)))
            .andExpect(jsonPath("$.members[0]", aMapWithSize(5)))
            .andExpect(jsonPath("$.members[0].userId").value(42))
            .andExpect(jsonPath("$.members[0].name").value("Current User"))
            .andExpect(jsonPath("$.members[0].level").value(2))
            .andExpect(jsonPath("$.members[0].points").value(15.5))
            .andExpect(jsonPath("$.members[1]", aMapWithSize(5)))
            .andExpect(jsonPath("$.members[1].userId").value(73))
            .andExpect(jsonPath("$.members[1].name").value("Other User"))
            .andExpect(jsonPath("$.members[1].level").value(3))
            .andExpect(jsonPath("$.members[1].points").value(0.0))
            .andExpect(jsonPath("$.members[0].email").doesNotExist())
            .andExpect(jsonPath("$.members[0].username").doesNotExist())
            .andExpect(jsonPath("$.members[0].password").doesNotExist())
            .andExpect(jsonPath("$.members[0].profile").doesNotExist())
            .andExpect(jsonPath("$.members[0].nutrition").doesNotExist())
            .andExpect(jsonPath("$.members[0].nutritionTarget").doesNotExist())
            .andExpect(jsonPath("$.members[0].mobile").doesNotExist())
            .andExpect(jsonPath("$.members[0].dateOfBirth").doesNotExist())
            .andExpect(jsonPath("$.members[0].bioGender").doesNotExist())
            .andExpect(jsonPath("$.members[0].heightCm").doesNotExist())
            .andExpect(jsonPath("$.members[0].weightKg").doesNotExist())
            .andExpect(jsonPath("$.members[0].city").doesNotExist())
            .andExpect(jsonPath("$.members[0].rank").doesNotExist())
            .andExpect(jsonPath("$.members[0].reward").doesNotExist())
            .andExpect(jsonPath("$.members[0].activeDays").doesNotExist())
            .andExpect(jsonPath("$.members[0].challenge").doesNotExist());

        verify(competitionService).getCurrentGroup(CURRENT_USER_ID);
    }

    @Test
    void unassignedCurrentCompetitionReturnsOkWithEmptyBody() throws Exception {
        when(competitionService.getCurrentGroup(CURRENT_USER_ID))
            .thenReturn(null);

        mockMvc.perform(get("/competition/current")
                .accept(MediaType.APPLICATION_JSON)
                .with(user(currentUser())))
            .andExpect(status().isOk())
            .andExpect(content().string(""));

        verify(competitionService).getCurrentGroup(CURRENT_USER_ID);
    }

    @Test
    void anonymousDebugGenerationIsRejectedWithoutGlobalSideEffects() throws Exception {
        mockMvc.perform(get("/competition/debug/generate-groups"))
            .andExpect(status().isUnauthorized());
        verifyNoInteractions(competitionService);
    }

    @Test
    void signedInUserCannotRegenerateWeeklyGroups() throws Exception {
        mockMvc.perform(get("/competition/debug/generate-groups")
                .with(user(currentUser())))
            .andExpect(status().isNotFound());
        verifyNoInteractions(competitionService);
    }

    private User currentUser() {
        User user = new User();
        user.setId(CURRENT_USER_ID);
        user.setEmail("current@example.com");
        user.setUsername("current-user");
        user.setPassword("encoded-password");
        return user;
    }
}
