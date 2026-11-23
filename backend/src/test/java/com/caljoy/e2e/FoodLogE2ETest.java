package com.caljoy.e2e;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import com.caljoy.support.SchedulerIsolation;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.caljoy.model.FoodLog;
import com.caljoy.repository.FoodLogRepository;
import com.caljoy.service.FoodAiService;
import com.jayway.jsonpath.JsonPath;

@SpringBootTest
@Import(SchedulerIsolation.class)
@AutoConfigureMockMvc
class FoodLogE2ETest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private FoodLogRepository foodLogRepository;

    @MockitoBean(enforceOverride = true)
    private FoodAiService foodAiService;

    @Test
    void foodLogLifecyclePersistsUpdatesListsAndSoftDeletes()
            throws Exception {
        String email = "food-log-lifecycle-e2e@example.com";
        String password = "password123";
        // Cover zero seconds, which LocalDateTime.toString() omits but JSON includes.
        LocalDateTime createdEventAt = LocalDateTime.now()
            .minusHours(1)
            .withSecond(0)
            .withNano(0);
        LocalDateTime updatedEventAt = createdEventAt.plusMinutes(15);
        String createdEventAtJson = createdEventAt.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        String updatedEventAtJson = updatedEventAt.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);

        mockMvc.perform(
            post("/user").with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "email": "%s",
                        "password": "%s"
                    }
                    """.formatted(email, password))
        )
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.email").value(email));

        MvcResult loginResult = mockMvc.perform(
            post("/login").with(csrf())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("username", email)
                .param("password", password)
        )
        .andExpect(status().is3xxRedirection())
        .andReturn();

        MockHttpSession session = (MockHttpSession) loginResult
            .getRequest()
            .getSession(false);
        assertNotNull(session);

        MvcResult createResult = mockMvc.perform(
            post("/log/food").with(csrf())
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "eventAt": "%s",
                        "deletedAt": null,
                        "foodLogItems": [
                            {
                                "foodId": null,
                                "foodName": "E2E Oatmeal",
                                "weightG": 100.0,
                                "calories": 200.0,
                                "proteinG": 8.0,
                                "carbsG": 30.0,
                                "fatG": 5.0,
                                "nutritionSource": "MANUAL"
                            }
                        ]
                    }
                    """.formatted(createdEventAt))
        )
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").isNumber())
        .andExpect(jsonPath("$.eventAt").value(createdEventAtJson))
        .andExpect(jsonPath("$.deletedAt").isEmpty())
        .andExpect(jsonPath("$.foodLogItems", hasSize(1)))
        .andExpect(jsonPath("$.foodLogItems[0].foodId").isEmpty())
        .andExpect(jsonPath("$.foodLogItems[0].foodName")
            .value("E2E Oatmeal"))
        .andExpect(jsonPath("$.foodLogItems[0].weightG").value(100.0))
        .andExpect(jsonPath("$.foodLogItems[0].calories").value(200.0))
        .andExpect(jsonPath("$.foodLogItems[0].proteinG").value(8.0))
        .andExpect(jsonPath("$.foodLogItems[0].carbsG").value(30.0))
        .andExpect(jsonPath("$.foodLogItems[0].fatG").value(5.0))
        .andExpect(jsonPath("$.foodLogItems[0].nutritionSource")
            .value("MANUAL"))
        .andExpect(jsonPath("$.totalCalories").value("200.0"))
        .andReturn();

        Number createdId = JsonPath.read(
            createResult.getResponse().getContentAsString(),
            "$.id"
        );
        Long foodLogId = createdId.longValue();

        mockMvc.perform(
            get("/log/food/{id}", foodLogId)
                .session(session)
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(foodLogId.intValue()))
        .andExpect(jsonPath("$.eventAt").value(createdEventAtJson))
        .andExpect(jsonPath("$.deletedAt").isEmpty())
        .andExpect(jsonPath("$.foodLogItems", hasSize(1)))
        .andExpect(jsonPath("$.foodLogItems[0].foodId").isEmpty())
        .andExpect(jsonPath("$.foodLogItems[0].foodName")
            .value("E2E Oatmeal"))
        .andExpect(jsonPath("$.foodLogItems[0].nutritionSource")
            .value("MANUAL"));

        mockMvc.perform(
            put("/log/food/{id}", foodLogId).with(csrf())
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "eventAt": "%s",
                        "deletedAt": null,
                        "foodLogItems": [
                            {
                                "foodId": null,
                                "foodName": "E2E Oatmeal Updated",
                                "weightG": 120.0,
                                "calories": 240.0,
                                "proteinG": 10.0,
                                "carbsG": 36.0,
                                "fatG": 6.0,
                                "nutritionSource": "MANUAL"
                            }
                        ]
                    }
                    """.formatted(updatedEventAt))
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(foodLogId.intValue()))
        .andExpect(jsonPath("$.eventAt").value(updatedEventAtJson))
        .andExpect(jsonPath("$.foodLogItems", hasSize(1)))
        .andExpect(jsonPath("$.foodLogItems[0].foodName")
            .value("E2E Oatmeal Updated"))
        .andExpect(jsonPath("$.foodLogItems[0].weightG").value(120.0))
        .andExpect(jsonPath("$.foodLogItems[0].calories").value(240.0))
        .andExpect(jsonPath("$.foodLogItems[0].proteinG").value(10.0))
        .andExpect(jsonPath("$.foodLogItems[0].carbsG").value(36.0))
        .andExpect(jsonPath("$.foodLogItems[0].fatG").value(6.0))
        .andExpect(jsonPath("$.totalCalories").value("240.0"));

        mockMvc.perform(
            get("/log/food/{id}", foodLogId)
                .session(session)
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(foodLogId.intValue()))
        .andExpect(jsonPath("$.eventAt").value(updatedEventAtJson))
        .andExpect(jsonPath("$.foodLogItems[0].foodName")
            .value("E2E Oatmeal Updated"))
        .andExpect(jsonPath("$.foodLogItems[0].calories").value(240.0))
        .andExpect(jsonPath("$.totalCalories").value("240.0"));

        mockMvc.perform(
            get("/log/food")
                .session(session)
                .param("page", "0")
                .param("limit", "10")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].id", hasItem(foodLogId.intValue())))
        .andExpect(jsonPath("$[0].foodLogItems[0].foodName")
            .value("E2E Oatmeal Updated"));

        mockMvc.perform(
            delete("/log/food/{id}", foodLogId).with(csrf())
                .session(session)
        )
        .andExpect(status().isNoContent());

        mockMvc.perform(
            get("/log/food")
                .session(session)
                .param("page", "0")
                .param("limit", "10")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].id", not(hasItem(foodLogId.intValue()))));

        mockMvc.perform(
            get("/log/food")
                .session(session)
                .param("page", "0")
                .param("limit", "10")
                .param("show_deleted", "true")
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].id", hasItem(foodLogId.intValue())))
        .andExpect(jsonPath("$[0].deletedAt").isNotEmpty())
        .andExpect(jsonPath("$[0].foodLogItems[0].foodName")
            .value("E2E Oatmeal Updated"))
        .andExpect(jsonPath("$[0].foodLogItems[0].calories").value(240.0));

        FoodLog persistedLog = foodLogRepository
            .findById(foodLogId)
            .orElseThrow();
        assertNotNull(persistedLog.getDeletedAt());
        assertEquals(1, persistedLog.getItems().size());
        assertEquals(
            "E2E Oatmeal Updated",
            persistedLog.getItems().get(0).getFoodName()
        );
        verifyNoInteractions(foodAiService);
    }
}
