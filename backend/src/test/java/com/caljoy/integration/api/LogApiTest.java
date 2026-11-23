package com.caljoy.integration.api;

import static org.hamcrest.Matchers.aMapWithSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.MethodArgumentNotValidException;

import com.caljoy.config.CaljoySecurityConfig;
import com.caljoy.controller.LogController;
import com.caljoy.dto.ActivityLogRequest;
import com.caljoy.dto.FoodLogItemRequest;
import com.caljoy.dto.FoodLogRequest;
import com.caljoy.model.ActivityLog;
import com.caljoy.model.ActivityReference;
import com.caljoy.model.FoodLog;
import com.caljoy.model.FoodLogItem;
import com.caljoy.model.FoodReference;
import com.caljoy.model.User;
import com.caljoy.model.enums.NutritionSource;
import com.caljoy.service.LogService;

@WebMvcTest(LogController.class)
@Import(CaljoySecurityConfig.class)
class LogApiTest {

    private static final Long CURRENT_USER_ID = 42L;
    private static final Long FOOD_LOG_ID = 101L;
    private static final Long ACTIVITY_LOG_ID = 202L;
    private static final Long FOOD_ID = 25L;
    private static final Long ACTIVITY_ID = 30L;
    private static final String ACTIVITY_NOTES = "Test activity";
    private static final LocalDateTime FOOD_EVENT_AT =
        LocalDateTime.of(2026, 9, 18, 9, 0);
    private static final LocalDateTime ACTIVITY_EVENT_AT =
        LocalDateTime.of(2026, 9, 18, 10, 0);
    private static final LocalDateTime CREATED_AT =
        LocalDateTime.of(2026, 9, 18, 10, 30);
    private static final LocalDateTime UPDATED_AT =
        LocalDateTime.of(2026, 9, 18, 10, 45);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LogService logService;

    @ParameterizedTest
    @ValueSource(strings = {"[]", "null"})
    void createFoodLogRejectsMissingItemsBeforeCallingService(String itemsJson) throws Exception {
        FoodLogRequest request = new FoodLogRequest(FOOD_EVENT_AT, null,
            "null".equals(itemsJson) ? null : List.of());
        when(logService.createFoodLog(CURRENT_USER_ID, request)).thenReturn(foodLog());

        var result = mockMvc.perform(post("/log/food").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"eventAt\":\"2026-09-18T09:00:00\",\"foodLogItems\":" + itemsJson + "}"))
            .andExpect(status().isBadRequest())
            .andExpect(content().string(""))
            .andReturn();

        assertMissingItemsViolation(result.getResolvedException());
        verifyNoInteractions(logService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"[]", "null"})
    void updateFoodLogRejectsMissingItemsBeforeCallingService(String itemsJson) throws Exception {
        FoodLogRequest request = new FoodLogRequest(FOOD_EVENT_AT, null,
            "null".equals(itemsJson) ? null : List.of());
        when(logService.updateFoodLog(CURRENT_USER_ID, FOOD_LOG_ID, request)).thenReturn(foodLog());

        var result = mockMvc.perform(put("/log/food/{id}", FOOD_LOG_ID).with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"eventAt\":\"2026-09-18T09:00:00\",\"foodLogItems\":" + itemsJson + "}"))
            .andExpect(status().isBadRequest())
            .andExpect(content().string(""))
            .andReturn();

        assertMissingItemsViolation(result.getResolvedException());
        verifyNoInteractions(logService);
    }

    private void assertMissingItemsViolation(Exception error) {
        var validation = assertInstanceOf(MethodArgumentNotValidException.class, error);
        var field = validation.getBindingResult().getFieldError("foodLogItems");
        assertNotNull(field);
        assertEquals("NotEmpty", field.getCode());
        assertEquals("At least one food item is required.", field.getDefaultMessage());
    }

    @Test
    void unauthenticatedLogRequestReturnsUnauthorizedWithoutCallingService()
            throws Exception {
        mockMvc.perform(get("/log")
                .param("page", "0")
                .param("limit", "10"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(logService);
    }

    @Test
    void createFoodLogUsesPrincipalAndReturnsCreatedResponse() throws Exception {
        FoodLogRequest request = foodLogRequest();
        when(logService.createFoodLog(CURRENT_USER_ID, request))
            .thenReturn(foodLog());

        mockMvc.perform(post("/log/food").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(foodLogJson("Saved food snapshot", 150.0, 300.0)))
            .andExpect(status().isCreated())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$", aMapWithSize(7)))
            .andExpect(jsonPath("$.id").value(FOOD_LOG_ID))
            .andExpect(jsonPath("$.eventAt").value("2026-09-18T09:00:00"))
            .andExpect(jsonPath("$.createdAt").value("2026-09-18T10:30:00"))
            .andExpect(jsonPath("$.updatedAt").value("2026-09-18T10:45:00"))
            .andExpect(jsonPath("$.deletedAt").isEmpty())
            .andExpect(jsonPath("$.foodLogItems", hasSize(1)))
            .andExpect(jsonPath("$.foodLogItems[0]", aMapWithSize(9)))
            .andExpect(jsonPath("$.foodLogItems[0].id").value(301))
            .andExpect(jsonPath("$.foodLogItems[0].foodId").value(FOOD_ID))
            .andExpect(jsonPath("$.foodLogItems[0].foodName")
                .value("Saved food snapshot"))
            .andExpect(jsonPath("$.foodLogItems[0].weightG").value(150.0))
            .andExpect(jsonPath("$.foodLogItems[0].calories").value(300.0))
            .andExpect(jsonPath("$.foodLogItems[0].proteinG").value(20.0))
            .andExpect(jsonPath("$.foodLogItems[0].carbsG").value(35.0))
            .andExpect(jsonPath("$.foodLogItems[0].fatG").value(8.0))
            .andExpect(jsonPath("$.foodLogItems[0].nutritionSource").value("DB"))
            .andExpect(jsonPath("$.totalCalories").value("300.0"))
            .andExpect(jsonPath("$.user").doesNotExist())
            .andExpect(jsonPath("$.email").doesNotExist())
            .andExpect(jsonPath("$.password").doesNotExist());

        verify(logService).createFoodLog(CURRENT_USER_ID, request);
    }

    @Test
    void getFoodLogsMapsAllQueryParameters() throws Exception {
        LocalDateTime before = LocalDateTime.of(2026, 9, 18, 12, 0);
        LocalDateTime after = LocalDateTime.of(2026, 9, 17, 12, 0);
        when(logService.getFoodLogs(
                CURRENT_USER_ID,
                0,
                10,
                before,
                after,
                true))
            .thenReturn(List.of());

        mockMvc.perform(get("/log/food")
                .with(user(currentUser()))
                .param("page", "0")
                .param("limit", "10")
                .param("before", "2026-09-18T12:00:00")
                .param("after", "2026-09-17T12:00:00")
                .param("show_deleted", "true"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$", hasSize(0)));

        verify(logService).getFoodLogs(
            CURRENT_USER_ID,
            0,
            10,
            before,
            after,
            true
        );
    }

    @Test
    void updateFoodLogUsesPrincipalPathIdAndRequest() throws Exception {
        FoodLogRequest request = foodLogRequest();
        when(logService.updateFoodLog(CURRENT_USER_ID, FOOD_LOG_ID, request))
            .thenReturn(foodLog());

        mockMvc.perform(put("/log/food/{id}", FOOD_LOG_ID).with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(foodLogJson("Saved food snapshot", 150.0, 300.0)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(FOOD_LOG_ID))
            .andExpect(jsonPath("$.foodLogItems[0].foodId").value(FOOD_ID))
            .andExpect(jsonPath("$.totalCalories").value("300.0"));

        verify(logService).updateFoodLog(CURRENT_USER_ID, FOOD_LOG_ID, request);
    }

    @Test
    void deleteFoodLogUsesPrincipalAndReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/log/food/{id}", FOOD_LOG_ID).with(csrf())
                .with(user(currentUser())))
            .andExpect(status().isNoContent())
            .andExpect(content().string(""));

        verify(logService, times(1)).deleteFoodLog(CURRENT_USER_ID, FOOD_LOG_ID);
    }

    @Test
    void createFoodLogRejectsInvalidNestedItemBeforeService() throws Exception {
        mockMvc.perform(post("/log/food").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(foodLogJson(" ", 150.0, 300.0)))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(logService);
    }

    @Test
    void createFoodLogAcceptsZeroCalorieItem() throws Exception {
        when(logService.createFoodLog(eq(CURRENT_USER_ID), any())).thenReturn(foodLog());

        mockMvc.perform(post("/log/food").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(foodLogJson("Water", 250.0, 0.0)))
            .andExpect(status().isCreated());
    }

    @ParameterizedTest
    @CsvSource({"Apple,150.0,-1.0", "Apple,20001.0,300.0", "Apple,150.0,20001.0"})
    void createFoodLogRejectsOutOfRangeNumbersBeforeService(String name, double weightG, double calories)
            throws Exception {
        mockMvc.perform(post("/log/food").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(foodLogJson(name, weightG, calories)))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(logService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"proteinG\":-0.1", "\"carbsG\":5000.1", "\"fatG\":-1"})
    void createFoodLogRejectsOutOfRangeMacrosBeforeService(String macro) throws Exception {
        String field = macro.substring(0, macro.indexOf(':'));
        String json = foodLogJson("Apple", 150.0, 300.0)
            .replaceAll(field + ":[0-9.]+", java.util.regex.Matcher.quoteReplacement(macro));
        mockMvc.perform(post("/log/food").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(logService);
    }

    @Test
    void createFoodLogRejectsOverlongFoodNameBeforeService() throws Exception {
        mockMvc.perform(post("/log/food").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(foodLogJson("a".repeat(151), 150.0, 300.0)))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(logService);
    }

    @Test
    void getFoodLogPropagatesNotFound() throws Exception {
        when(logService.getFoodLog(CURRENT_USER_ID, FOOD_LOG_ID))
            .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));

        mockMvc.perform(get("/log/food/{id}", FOOD_LOG_ID)
                .with(user(currentUser())))
            .andExpect(status().isNotFound());

        verify(logService).getFoodLog(CURRENT_USER_ID, FOOD_LOG_ID);
    }

    @Test
    void createActivityLogUsesPrincipalAndReturnsCreatedResponse()
            throws Exception {
        ActivityLogRequest request = activityLogRequest();
        when(logService.createActivityLog(CURRENT_USER_ID, request))
            .thenReturn(activityLog());

        mockMvc.perform(post("/log/activity").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(activityLogJson(45.0)))
            .andExpect(status().isCreated())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$", aMapWithSize(10)))
            .andExpect(jsonPath("$.activityLogId").value(ACTIVITY_LOG_ID))
            .andExpect(jsonPath("$.activityId").value(ACTIVITY_ID))
            .andExpect(jsonPath("$.detail1Value").value(45.0))
            .andExpect(jsonPath("$.detail2Value").value(2.0))
            .andExpect(jsonPath("$.caloriesBurned").value(180.0))
            .andExpect(jsonPath("$.notes").value(ACTIVITY_NOTES))
            .andExpect(jsonPath("$.eventAt").value("2026-09-18T10:00:00"))
            .andExpect(jsonPath("$.createdAt").value("2026-09-18T10:30:00"))
            .andExpect(jsonPath("$.updatedAt").value("2026-09-18T10:45:00"))
            .andExpect(jsonPath("$.deletedAt").isEmpty())
            .andExpect(jsonPath("$.user").doesNotExist())
            .andExpect(jsonPath("$.email").doesNotExist())
            .andExpect(jsonPath("$.password").doesNotExist());

        verify(logService).createActivityLog(CURRENT_USER_ID, request);
    }

    @Test
    void getActivityLogsUsesOptionalParameterDefaults() throws Exception {
        when(logService.getActivityLogs(
                CURRENT_USER_ID,
                0,
                10,
                null,
                null,
                false))
            .thenReturn(List.of());

        mockMvc.perform(get("/log/activity")
                .with(user(currentUser()))
                .param("page", "0")
                .param("limit", "10"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$", hasSize(0)));

        verify(logService).getActivityLogs(
            CURRENT_USER_ID,
            0,
            10,
            null,
            null,
            false
        );
    }

    @Test
    void updateActivityLogUsesPrincipalPathIdAndRequest() throws Exception {
        ActivityLogRequest request = activityLogRequest();
        when(logService.updateActivityLog(
                CURRENT_USER_ID,
                ACTIVITY_LOG_ID,
                request))
            .thenReturn(activityLog());

        mockMvc.perform(put("/log/activity/{id}", ACTIVITY_LOG_ID).with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(activityLogJson(45.0)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.activityLogId").value(ACTIVITY_LOG_ID))
            .andExpect(jsonPath("$.activityId").value(ACTIVITY_ID))
            .andExpect(jsonPath("$.detail1Value").value(45.0))
            .andExpect(jsonPath("$.notes").value(ACTIVITY_NOTES));

        verify(logService).updateActivityLog(
            CURRENT_USER_ID,
            ACTIVITY_LOG_ID,
            request
        );
    }

    @Test
    void deleteActivityLogUsesPrincipalAndReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/log/activity/{id}", ACTIVITY_LOG_ID).with(csrf())
                .with(user(currentUser())))
            .andExpect(status().isNoContent())
            .andExpect(content().string(""));

        verify(logService, times(1))
            .deleteActivityLog(CURRENT_USER_ID, ACTIVITY_LOG_ID);
    }

    @Test
    void createActivityLogRejectsInvalidRequestBeforeService() throws Exception {
        mockMvc.perform(post("/log/activity").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(activityLogJson(0.0)))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(logService);
    }

    @Test
    void createActivityLogPropagatesServiceBadRequest() throws Exception {
        ActivityLogRequest request = activityLogRequest();
        when(logService.createActivityLog(CURRENT_USER_ID, request))
            .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST));

        mockMvc.perform(post("/log/activity").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(activityLogJson(45.0)))
            .andExpect(status().isBadRequest());

        verify(logService).createActivityLog(CURRENT_USER_ID, request);
    }

    @Test
    void getMixedLogsSerializesUnwrappedFoodAndActivityResponses()
            throws Exception {
        when(logService.getFoodLogs(
                CURRENT_USER_ID,
                0,
                10,
                null,
                null,
                false))
            .thenReturn(List.of(foodLog()));
        when(logService.getActivityLogs(
                CURRENT_USER_ID,
                0,
                10,
                null,
                null,
                false))
            .thenReturn(List.of(activityLog()));

        mockMvc.perform(get("/log")
                .with(user(currentUser()))
                .param("page", "0")
                .param("limit", "10"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$", hasSize(2)))
            .andExpect(jsonPath("$[0].type").value("ACTIVITY"))
            .andExpect(jsonPath("$[0].activityLogId").value(ACTIVITY_LOG_ID))
            .andExpect(jsonPath("$[0].activityId").value(ACTIVITY_ID))
            .andExpect(jsonPath("$[0].notes").value(ACTIVITY_NOTES))
            .andExpect(jsonPath("$[0].log").doesNotExist())
            .andExpect(jsonPath("$[0].foodLogItems").doesNotExist())
            .andExpect(jsonPath("$[0].user").doesNotExist())
            .andExpect(jsonPath("$[0].password").doesNotExist())
            .andExpect(jsonPath("$[1].type").value("FOOD"))
            .andExpect(jsonPath("$[1].id").value(FOOD_LOG_ID))
            .andExpect(jsonPath("$[1].foodLogItems", hasSize(1)))
            .andExpect(jsonPath("$[1].totalCalories").value("300.0"))
            .andExpect(jsonPath("$[1].log").doesNotExist())
            .andExpect(jsonPath("$[1].activityLogId").doesNotExist())
            .andExpect(jsonPath("$[1].user").doesNotExist())
            .andExpect(jsonPath("$[1].password").doesNotExist());

        verify(logService).getFoodLogs(
            CURRENT_USER_ID,
            0,
            10,
            null,
            null,
            false
        );
        verify(logService).getActivityLogs(
            CURRENT_USER_ID,
            0,
            10,
            null,
            null,
            false
        );
    }

    @Test
    void malformedDateFilterReturnsBadRequestWithoutCallingService()
            throws Exception {
        mockMvc.perform(get("/log/food")
                .with(user(currentUser()))
                .param("page", "0")
                .param("limit", "10")
                .param("before", "not-a-date"))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(logService);
    }

    private User currentUser() {
        User user = new User();
        user.setId(CURRENT_USER_ID);
        user.setEmail("current@example.com");
        user.setUsername("current-user");
        user.setPassword("{noop}secret");
        return user;
    }

    private FoodLogRequest foodLogRequest() {
        return new FoodLogRequest(
            FOOD_EVENT_AT,
            null,
            List.of(new FoodLogItemRequest(
                FOOD_ID,
                "Saved food snapshot",
                150.0,
                300.0,
                20.0,
                35.0,
                8.0,
                NutritionSource.DB
            ))
        );
    }

    private FoodLog foodLog() {
        FoodReference reference = new FoodReference();
        reference.setId(FOOD_ID);

        FoodLogItem item = new FoodLogItem();
        item.setId(301L);
        item.setFoodReference(reference);
        item.setFoodName("Saved food snapshot");
        item.setWeightG(150.0);
        item.setCalories(300.0);
        item.setProteinG(20.0);
        item.setCarbsG(35.0);
        item.setFatG(8.0);
        item.setNutritionSource(NutritionSource.DB);

        FoodLog log = new FoodLog();
        log.setId(FOOD_LOG_ID);
        log.setEventAt(FOOD_EVENT_AT);
        log.setCreatedAt(CREATED_AT);
        log.setUpdatedAt(UPDATED_AT);
        log.getItems().add(item);
        return log;
    }

    private ActivityLogRequest activityLogRequest() {
        return new ActivityLogRequest(
            ACTIVITY_ID,
            45.0,
            2.0,
            180.0,
            ACTIVITY_NOTES,
            ACTIVITY_EVENT_AT
        );
    }

    private ActivityLog activityLog() {
        ActivityReference reference = new ActivityReference();
        reference.setId(ACTIVITY_ID);

        ActivityLog log = new ActivityLog();
        log.setId(ACTIVITY_LOG_ID);
        log.setActivityReference(reference);
        log.setDetail1Value(45.0);
        log.setDetail2Value(2.0);
        log.setCaloriesBurned(180.0);
        log.setNotes(ACTIVITY_NOTES);
        log.setEventAt(ACTIVITY_EVENT_AT);
        log.setCreatedAt(CREATED_AT);
        log.setUpdatedAt(UPDATED_AT);
        return log;
    }

    private String foodLogJson(String foodName, double weightG, double calories) {
        return "{"
            + "\"eventAt\":\"2026-09-18T09:00:00\","
            + "\"foodLogItems\":[{"
            + "\"foodId\":25,"
            + "\"foodName\":\"" + foodName + "\","
            + "\"weightG\":" + weightG + ","
            + "\"calories\":" + calories + ","
            + "\"proteinG\":20.0,"
            + "\"carbsG\":35.0,"
            + "\"fatG\":8.0,"
            + "\"nutritionSource\":\"DB\""
            + "}]}";
    }

    private String activityLogJson(double detail1Value) {
        return "{"
            + "\"activityId\":30,"
            + "\"detail1Value\":" + detail1Value + ","
            + "\"detail2Value\":2.0,"
            + "\"caloriesBurned\":180.0,"
            + "\"notes\":\"" + ACTIVITY_NOTES + "\","
            + "\"eventAt\":\"2026-09-18T10:00:00\""
            + "}";
    }
}
