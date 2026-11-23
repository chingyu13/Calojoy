package com.caljoy.e2e;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.json.JsonCompareMode.STRICT;
import java.time.*;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import com.caljoy.model.enums.XpSourceType;
import com.caljoy.repository.*;
import com.caljoy.service.*;
import com.caljoy.support.SchedulerIsolation;
import com.jayway.jsonpath.JsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@Import(SchedulerIsolation.class)
class StreakWorkflowE2ETest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired XpTransactionRepository transactions;
    @Autowired FoodLogRepository foodLogs;
    @Autowired ActivityReferenceRepository activities;
    @MockitoBean(enforceOverride = true) FoodAiService foodAiService;
    @MockitoSpyBean StreakChallengeService streakService;

    @Test void registerLoginActivateAndLogTodayUpdatesOnlyOwnChallengeWithoutEditDeleteActivityOrPrematureReward() throws Exception {
        LocalDate today = LocalDate.of(2026, 12, 31);
        LocalDateTime now = today.atTime(18, 0);
        try (MockedStatic<LocalDate> dates = mockStatic(LocalDate.class, CALLS_REAL_METHODS);
             MockedStatic<LocalDateTime> times = mockStatic(LocalDateTime.class, CALLS_REAL_METHODS)) {
            dates.when(LocalDate::now).thenReturn(today);
            times.when(LocalDateTime::now).thenReturn(now);
            MockHttpSession owner = registerAndLogin("streak-flow-e2e@example.com");
            MockHttpSession other = registerAndLogin("streak-other-e2e@example.com");
            Long ownerId = users.findByEmailOrUsername("streak-flow-e2e@example.com", "streak-flow-e2e@example.com").orElseThrow().getId();
            var activation = mvc.perform(put("/streak-challenge").with(csrf()).session(owner).contentType(MediaType.APPLICATION_JSON)
                .content("{\"appStreakTarget\":10}")).andExpect(status().isCreated()).andReturn();
            Number challengeId = JsonPath.read(activation.getResponse().getContentAsString(), "$.id");
            String initial = """
                {"id":%s,"startedAt":"2026-12-31","appLastActiveDate":null,"appStreakTarget":10,"status":"ONGOING","completedAt":null}
                """.formatted(challengeId);
            mvc.perform(get("/streak-challenge").session(owner)).andExpect(status().isOk()).andExpect(content().json(initial, STRICT));
            long foodCount = foodLogs.count();
            clearInvocations(streakService);
            mvc.perform(post("/log/food").with(csrf()).session(owner).contentType(MediaType.APPLICATION_JSON)
                .content("{\"eventAt\":\"2026-12-31T17:00:00\",\"foodLogItems\":[]}"))
                .andExpect(status().isBadRequest());
            assertEquals(foodCount, foodLogs.count());
            verify(streakService, never()).updateStreak(anyLong());
            mvc.perform(get("/streak-challenge").session(owner)).andExpect(content().json(initial, STRICT));
            String meal = """
                {"eventAt":"2026-12-31T17:00:00","foodLogItems":[{"foodId":null,"foodName":"Streak meal",
                 "weightG":100,"calories":200,"proteinG":8,"carbsG":30,"fatG":5,"nutritionSource":"MANUAL"}]}
                """;
            var created = mvc.perform(post("/log/food").with(csrf()).session(owner).contentType(MediaType.APPLICATION_JSON).content(meal))
                .andExpect(status().isCreated()).andReturn();
            Number foodId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
            assertEquals(foodCount + 1, foodLogs.count());
            verify(streakService).updateStreak(ownerId);
            String progressed = initial.replace("\"appLastActiveDate\":null", "\"appLastActiveDate\":\"2026-12-31\"");
            mvc.perform(get("/streak-challenge").session(owner)).andExpect(content().json(progressed, STRICT));
            clearInvocations(streakService);
            mvc.perform(put("/log/food/{id}", foodId).with(csrf()).session(owner).contentType(MediaType.APPLICATION_JSON).content(meal))
                .andExpect(status().isOk());
            mvc.perform(delete("/log/food/{id}", foodId).with(csrf()).session(owner)).andExpect(status().isNoContent());
            verify(streakService, never()).updateStreak(anyLong());
            com.caljoy.model.ActivityReference activity = new com.caljoy.model.ActivityReference();
            activity.setActivityName("streak-e2e-walk"); activity.setDetail1Name("duration"); activity.setDetail1Unit("minutes");
            activity.setDetail1PointPerUnit(1.0); activity.setDetail1MaxScoredValue(60.0);
            activity.setDetail2PointPerUnit(0.0); activity.setDetail2MaxScoredValue(0.0); activities.saveAndFlush(activity);
            String exercise = """
                {"activityId":%s,"detail1Value":20,"caloriesBurned":100,"eventAt":"2026-12-31T17:00:00"}
                """.formatted(activity.getId());
            mvc.perform(post("/log/activity").with(csrf()).session(owner).contentType(MediaType.APPLICATION_JSON)
                .content(exercise.replace("\"detail1Value\":20", "\"detail1Value\":0"))).andExpect(status().isBadRequest());
            verify(streakService, never()).updateStreak(anyLong());
            var activityCreated = mvc.perform(post("/log/activity").with(csrf()).session(owner).contentType(MediaType.APPLICATION_JSON).content(exercise))
                .andExpect(status().isCreated()).andReturn();
            Number activityId = JsonPath.read(activityCreated.getResponse().getContentAsString(), "$.activityLogId");
            verify(streakService).updateStreak(ownerId);
            mvc.perform(get("/xp/level").session(owner)).andExpect(status().isOk()).andExpect(content().string("1"));
            mvc.perform(get("/xp/latest").session(owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$", aMapWithSize(7))).andExpect(jsonPath("$.sourceType").value("ACTIVITY"))
                .andExpect(jsonPath("$.foodLogId").isEmpty()).andExpect(jsonPath("$.activityLogId").value(activityId.intValue()))
                .andExpect(jsonPath("$.points").value(20.0)).andExpect(jsonPath("$.eventDate").value("2026-12-31"))
                .andExpect(jsonPath("$.xpTransactionId").isNumber()).andExpect(jsonPath("$.createdAt").isNotEmpty());
            mvc.perform(get("/xp/latest").session(other)).andExpect(status().isOk()).andExpect(content().string(""));
            clearInvocations(streakService);
            mvc.perform(put("/log/activity/{id}", activityId).with(csrf()).session(owner).contentType(MediaType.APPLICATION_JSON).content(exercise))
                .andExpect(status().isOk());
            mvc.perform(delete("/log/activity/{id}", activityId).with(csrf()).session(owner)).andExpect(status().isNoContent());
            verify(streakService, never()).updateStreak(anyLong());
            mvc.perform(get("/streak-challenge/history").session(owner)).andExpect(content().json("[" + progressed + "]", STRICT));
            mvc.perform(get("/streak-challenge").session(other)).andExpect(status().isOk()).andExpect(content().string(""));
            mvc.perform(get("/streak-challenge/history").session(other)).andExpect(content().json("[]", STRICT));
            assertTrue(transactions.findByUserIdOrderByCreatedAtDesc(ownerId).stream()
                .noneMatch(tx -> tx.getSourceType() == XpSourceType.STREAK_CHALLENGE_BONUS));
            verifyNoInteractions(foodAiService);
        }
    }
    private MockHttpSession registerAndLogin(String email) throws Exception {
        mvc.perform(post("/user").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
            .andExpect(status().isCreated());
        var loggedIn = mvc.perform(post("/login").with(csrf()).contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .param("username", email).param("password", "password123")).andExpect(status().is3xxRedirection()).andReturn();
        MockHttpSession session = (MockHttpSession) loggedIn.getRequest().getSession(false);
        assertNotNull(session); return session;
    }
}
