package com.caljoy.e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import com.caljoy.support.SchedulerIsolation;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.caljoy.model.Location;
import com.caljoy.model.User;
import com.caljoy.repository.LocationRepository;
import com.caljoy.repository.UserRepository;
import com.caljoy.service.FoodAiService;

@SpringBootTest
@Import(SchedulerIsolation.class)
@AutoConfigureMockMvc
class UserE2ETest {

    private static final Long TEST_CITY_ID = 900_001L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LocationRepository locationRepository;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean(enforceOverride = true)
    private FoodAiService foodAiService;

    private Location testLocation;

    @BeforeEach
    void setUp() {
        Location location = new Location();
        location.setCityId(TEST_CITY_ID);
        location.setCountry("Test Country");
        location.setCity("Test City");
        location.setTimezone("Australia/Sydney");
        testLocation = locationRepository.saveAndFlush(location);
    }

    @Test
    void registerLoginAndCreateProfile() throws Exception {

        String email = "user-lifecycle-e2e@example.com";
        String password = "password123";

        // 1. Register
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

        // 2. Login using Spring Security form login
        MvcResult loginResult = mockMvc.perform(
            post("/login").with(csrf())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("username", email)
                .param("password", password)
        )
        .andExpect(status().is3xxRedirection())
        .andReturn();

        // 3. Keep the authenticated session from the login
        MockHttpSession session = (MockHttpSession) loginResult
            .getRequest()
            .getSession(false);
        assertNotNull(session);

        // 4. Verify the session resolves the registered current user
        mockMvc.perform(
            get("/user")
                .session(session)
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value(email));

        // 5. Create profile
        mockMvc.perform(
            put("/user/profile").with(csrf())
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "name": "E2E Test User",
                        "username": "userlifecyclee2e",
                        "mobile": "0400000000",
                        "bioGender": "MALE",
                        "dateOfBirth": "2000-01-01",
                        "heightCm": 180.0,
                        "weightKg": 75.0,
                        "cityId": %d
                    }
                    """.formatted(testLocation.getCityId()))
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("E2E Test User"))
        .andExpect(jsonPath("$.username").value("userlifecyclee2e"))
        .andExpect(jsonPath("$.mobile").value("0400000000"))
        .andExpect(jsonPath("$.city.cityId").value(
            testLocation.getCityId().intValue()
        ))
        .andExpect(jsonPath("$.city.country").value("Test Country"))
        .andExpect(jsonPath("$.city.city").value("Test City"))
        .andExpect(jsonPath("$.city.timezone").value("Australia/Sydney"))
        .andExpect(jsonPath("$.nutritionTarget").isNotEmpty());

        // 6. Verify profile can be retrieved while authenticated
        mockMvc.perform(
            get("/user/profile")
                .session(session)
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("E2E Test User"))
        .andExpect(jsonPath("$.username").value("userlifecyclee2e"))
        .andExpect(jsonPath("$.city.cityId").value(
            testLocation.getCityId().intValue()
        ))
        .andExpect(jsonPath("$.city.city").value("Test City"))
        .andExpect(jsonPath("$.nutritionTarget").isNotEmpty());

        User persistedUser = userRepository
            .findByEmailOrUsername(email, email)
            .orElseThrow();
        assertEquals("E2E Test User", persistedUser.getName());
        assertEquals(
            testLocation.getCityId(),
            persistedUser.getCity().getCityId()
        );
        assertNotNull(persistedUser.getLatestNutritionAt());
        assertNotNull(persistedUser.getNutritionTarget());
        verifyNoInteractions(foodAiService);
    }
}
