package com.caljoy.integration.api;

import static org.hamcrest.Matchers.aMapWithSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.config.CaljoySecurityConfig;
import com.caljoy.controller.UserController;
import com.caljoy.dto.ProfileRequest;
import com.caljoy.dto.UserRegistrationRequest;
import com.caljoy.model.Location;
import com.caljoy.model.NutritionTarget;
import com.caljoy.model.User;
import com.caljoy.model.enums.Gender;
import com.caljoy.service.UserService;

@WebMvcTest(UserController.class)
@Import(CaljoySecurityConfig.class)
class UserApiTest {

    private static final Long CURRENT_USER_ID = 42L;
    private static final Long CITY_ID = 10L;
    private static final LocalDate DATE_OF_BIRTH = LocalDate.of(1990, 1, 15);
    private static final LocalDateTime CREATED_AT =
        LocalDateTime.of(2026, 9, 18, 10, 0);
    private static final LocalDateTime UPDATED_AT =
        LocalDateTime.of(2026, 9, 18, 11, 0);
    private static final LocalDateTime CALCULATED_AT =
        LocalDateTime.of(2026, 9, 18, 10, 30);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @Test
    void getCurrentUserUsesAuthenticatedPrincipalAndReturnsOkPublicResponse()
            throws Exception {
        mockMvc.perform(get("/user")
                .with(user(currentUser())))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$", aMapWithSize(4)))
            .andExpect(jsonPath("$.admin").value(false))
            .andExpect(jsonPath("$.email").value("current@example.com"))
            .andExpect(jsonPath("$.username").value("current-user"))
            .andExpect(jsonPath("$.id").value(CURRENT_USER_ID))
            .andExpect(jsonPath("$.password").doesNotExist())
            .andExpect(jsonPath("$.passwordHash").doesNotExist())
            .andExpect(jsonPath("$.authorities").doesNotExist());

        verifyNoInteractions(userService);
    }

    @Test
    void createUserAllowsUnauthenticatedRegistrationAndReturnsCreatedResponse()
            throws Exception {
        UserRegistrationRequest request = registrationRequest();
        User registered = new User();
        registered.setId(73L);
        registered.setEmail(request.email());
        registered.setPassword("encoded-password");
        when(userService.createUser(request)).thenReturn(registered);

        mockMvc.perform(post("/user").with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(registrationJson("new.user@example.com", "password123")))
            .andExpect(status().isCreated())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$", aMapWithSize(4)))
            .andExpect(jsonPath("$.admin").value(false))
            .andExpect(jsonPath("$.email").value("new.user@example.com"))
            .andExpect(jsonPath("$.username").value(nullValue()))
            .andExpect(jsonPath("$.id").value(73))
            .andExpect(jsonPath("$.password").doesNotExist())
            .andExpect(jsonPath("$.passwordHash").doesNotExist());

        verify(userService).createUser(request);
    }

    @Test
    void createUserRejectsInvalidRequestBeforeService() throws Exception {
        mockMvc.perform(post("/user").with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(registrationJson("not-an-email", "short")))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(userService);
    }

    @Test
    void createUserPropagatesDuplicateEmailConflict() throws Exception {
        UserRegistrationRequest request = registrationRequest();
        when(userService.createUser(request))
            .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT));

        mockMvc.perform(post("/user").with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(registrationJson("new.user@example.com", "password123")))
            .andExpect(status().isConflict());

        verify(userService).createUser(request);
    }

    @Test
    void unauthenticatedProfileRequestReturnsUnauthorizedWithoutCallingService()
            throws Exception {
        mockMvc.perform(get("/user/profile"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService);
    }

    @Test
    void getProfileUsesPrincipalIdAndReturnsPublicProfileResponse()
            throws Exception {
        when(userService.getProfile(CURRENT_USER_ID)).thenReturn(profileUser());

        mockMvc.perform(get("/user/profile")
                .with(user(currentUser())))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$", aMapWithSize(13)))
            .andExpect(jsonPath("$.name").value("Test User"))
            .andExpect(jsonPath("$.username").value("test-user"))
            .andExpect(jsonPath("$.bioGender").value("FEMALE"))
            .andExpect(jsonPath("$.goal").value("NUTRITION_BALANCE"))
            .andExpect(jsonPath("$.dateOfBirth").value("1990-01-15"))
            .andExpect(jsonPath("$.city", aMapWithSize(4)))
            .andExpect(jsonPath("$.city.cityId").value(CITY_ID))
            .andExpect(jsonPath("$.city.city").value("Sydney"))
            .andExpect(jsonPath("$.city.timezone").value("Australia/Sydney"))
            .andExpect(jsonPath("$.nutritionTarget", aMapWithSize(6)))
            .andExpect(jsonPath("$.nutritionTarget.calculatedAt")
                .value("2026-09-18T10:30:00"))
            .andExpect(jsonPath("$.nutritionTarget.dailyCalorieIntakeTargetKcal")
                .value(1500.0))
            .andExpect(jsonPath("$.email").doesNotExist())
            .andExpect(jsonPath("$.password").doesNotExist())
            .andExpect(jsonPath("$.passwordHash").doesNotExist());

        verify(userService).getProfile(CURRENT_USER_ID);
    }

    @Test
    void getNutritionTargetsReturnsTheUsersTargetHistory()
            throws Exception {
        NutritionTarget target = profileUser().getNutritionTarget();
        when(userService.getNutritionTargets(CURRENT_USER_ID))
            .thenReturn(List.of(target));

        mockMvc.perform(get("/user/nutrition-targets")
                .with(user(currentUser())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].calculatedAt").value("2026-09-18T10:30:00"))
            .andExpect(jsonPath("$[0].dailyCalorieIntakeTargetKcal").value(1500.0))
            .andExpect(jsonPath("$[0].weeklyCalorieBurnTargetKcal").value(1050.0));

        verify(userService).getNutritionTargets(CURRENT_USER_ID);
    }

    @Test
    void getNutritionTargetsRequiresSignIn() throws Exception {
        mockMvc.perform(get("/user/nutrition-targets"))
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService);
    }

    @Test
    void getProfileReturnsOkWithEmptyBodyWhenProfileIsIncomplete()
            throws Exception {
        User incompleteProfile = new User();
        incompleteProfile.setId(CURRENT_USER_ID);
        incompleteProfile.setEmail("current@example.com");
        incompleteProfile.setPassword("encoded-password");
        when(userService.getProfile(CURRENT_USER_ID)).thenReturn(incompleteProfile);

        mockMvc.perform(get("/user/profile")
                .with(user(currentUser())))
            .andExpect(status().isOk())
            .andExpect(content().string(""));

        verify(userService).getProfile(CURRENT_USER_ID);
    }

    @Test
    void saveProfileUsesPrincipalIdAndReturnsUpdatedProfile() throws Exception {
        ProfileRequest request = profileRequest();
        when(userService.saveProfile(CURRENT_USER_ID, request))
            .thenReturn(profileUser());

        mockMvc.perform(put("/user/profile").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(profileJson("Test User")))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.name").value("Test User"))
            .andExpect(jsonPath("$.username").value("test-user"))
            .andExpect(jsonPath("$.mobile").value("0400000000"))
            .andExpect(jsonPath("$.city.cityId").value(CITY_ID))
            .andExpect(jsonPath("$.nutritionTarget.dailyProteinG").value(48.0))
            .andExpect(jsonPath("$.email").doesNotExist())
            .andExpect(jsonPath("$.password").doesNotExist())
            .andExpect(jsonPath("$.passwordHash").doesNotExist());

        verify(userService).saveProfile(CURRENT_USER_ID, request);
    }

    @Test
    void saveProfileRejectsInvalidRequestBeforeService() throws Exception {
        mockMvc.perform(put("/user/profile").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(profileJson("")))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(userService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"heightCm\":165.0,", "\"weightKg\":60.0,"})
    void saveProfileRejectsMissingHeightOrWeightBeforeService(String field) throws Exception {
        mockMvc.perform(put("/user/profile").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(profileJson("Test User").replace(field, "")))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(userService);
    }

    @Test
    void saveProfilePropagatesUnsupportedCityBadRequest() throws Exception {
        ProfileRequest request = profileRequest();
        when(userService.saveProfile(CURRENT_USER_ID, request))
            .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST));

        mockMvc.perform(put("/user/profile").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(profileJson("Test User")))
            .andExpect(status().isBadRequest());

        verify(userService).saveProfile(CURRENT_USER_ID, request);
    }

    @Test
    void saveProfilePropagatesUsernameConflict() throws Exception {
        ProfileRequest request = profileRequest();
        when(userService.saveProfile(CURRENT_USER_ID, request))
            .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT));

        mockMvc.perform(put("/user/profile").with(csrf())
                .with(user(currentUser()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(profileJson("Test User")))
            .andExpect(status().isConflict());

        verify(userService).saveProfile(CURRENT_USER_ID, request);
    }

    private User currentUser() {
        User user = new User();
        user.setId(CURRENT_USER_ID);
        user.setEmail("current@example.com");
        user.setUsername("current-user");
        user.setPassword("{noop}secret");
        return user;
    }

    private UserRegistrationRequest registrationRequest() {
        return new UserRegistrationRequest(
            "new.user@example.com",
            "password123"
        );
    }

    private ProfileRequest profileRequest() {
        return new ProfileRequest(
            "Test User",
            "test-user",
            "0400000000",
            Gender.FEMALE,
            DATE_OF_BIRTH,
            165.0,
            60.0,
            CITY_ID,
            null
        );
    }

    private User profileUser() {
        Location city = new Location();
        city.setCityId(CITY_ID);
        city.setCountry("Australia");
        city.setCity("Sydney");
        city.setTimezone("Australia/Sydney");

        NutritionTarget target = new NutritionTarget();
        target.setCalculatedAt(CALCULATED_AT);
        target.setWeeklyCalorieBurnTargetKcal(1050.0);
        target.setDailyCalorieIntakeTargetKcal(1500.0);
        target.setDailyProteinG(48.0);
        target.setDailyCarbsG(207.5);
        target.setDailyFatG(50.0);

        User user = new User();
        user.setId(CURRENT_USER_ID);
        user.setEmail("current@example.com");
        user.setUsername("test-user");
        user.setName("Test User");
        user.setMobile("0400000000");
        user.setBioGender(Gender.FEMALE);
        user.setDateOfBirth(DATE_OF_BIRTH);
        user.setHeightCm(165.0);
        user.setWeightKg(60.0);
        user.setCity(city);
        user.setCreatedAt(CREATED_AT);
        user.setUpdatedAt(UPDATED_AT);
        user.setNutritionTarget(target);
        user.setPassword("encoded-password");
        return user;
    }

    private String registrationJson(String email, String password) {
        return "{"
            + "\"email\":\"" + email + "\","
            + "\"password\":\"" + password + "\""
            + "}";
    }

    private String profileJson(String name) {
        return "{"
            + "\"name\":\"" + name + "\","
            + "\"username\":\"test-user\","
            + "\"mobile\":\"0400000000\","
            + "\"bioGender\":\"FEMALE\","
            + "\"dateOfBirth\":\"1990-01-15\","
            + "\"heightCm\":165.0,"
            + "\"weightKg\":60.0,"
            + "\"cityId\":10"
            + "}";
    }
}
