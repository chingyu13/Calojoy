package com.caljoy.integration.service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.caljoy.dto.ProfileRequest;
import com.caljoy.model.Location;
import com.caljoy.model.NutritionTarget;
import com.caljoy.model.User;
import com.caljoy.model.enums.Gender;
import com.caljoy.repository.LocationRepository;
import com.caljoy.repository.NutritionTargetRepository;
import com.caljoy.repository.UserRepository;
import com.caljoy.service.UserService;
import com.caljoy.service.XpService;

@DataJpaTest
@Import({UserService.class, XpService.class, UserServiceProfileIntegrationTest.TestConfig.class})
class UserServiceProfileIntegrationTest {

    private static final LocalDate BIRTHDAY = LocalDate.of(1990, 1, 15);
    private static final LocalDateTime ORIGINAL_TIMESTAMP = LocalDateTime.of(2026, 9, 1, 8, 0);
    private static final Long ORIGINAL_CITY = 900_101L;
    private static final Long UPDATED_CITY = 900_102L;

    @Autowired private UserService userService;
    @Autowired private UserRepository userRepository;
    @Autowired private LocationRepository locationRepository;
    @Autowired private NutritionTargetRepository targetRepository;
    @Autowired private TestEntityManager entityManager;

    private Long userId;

    @BeforeEach
    void setUp() {
        Location city = city(ORIGINAL_CITY, "Original city");
        city(UPDATED_CITY, "Updated city");
        User user = new User();
        user.setEmail("profile-recalculation@example.com");
        user.setUsername("profile-user");
        user.setPassword("unused-test-password");
        user.setName("Original Name");
        user.setMobile("0400000000");
        user.setBioGender(Gender.MALE);
        user.setDateOfBirth(BIRTHDAY);
        user.setHeightCm(180.0);
        user.setWeightKg(80.0);
        user.setCity(city);
        userId = userRepository.saveAndFlush(user).getId();

        NutritionTarget target = new NutritionTarget();
        target.setUserId(userId);
        target.setCalculatedAt(ORIGINAL_TIMESTAMP);
        target.setDailyCalorieIntakeTargetKcal(2100.0);
        target.setWeeklyCalorieBurnTargetKcal(1470.0);
        target.setDailyProteinG(64.0);
        target.setDailyFatG(70.0);
        target.setDailyCarbsG(303.5);
        targetRepository.saveAndFlush(target);
        user.setLatestNutritionAt(ORIGINAL_TIMESTAMP);
        user.setNutritionTarget(target);
        flushAndClear();
    }

    @Test
    void identicalInputsKeepOneHistoryRowAndThePersistedLatestTarget() {
        ProfileRequest request = request("Original Name", "profile-user", "0400000000",
            180.0, 80.0, ORIGINAL_CITY);

        userService.saveProfile(userId, request);
        flushAndClear();

        User persisted = userRepository.findById(userId).orElseThrow();
        assertEquals(1, history().size());
        assertOriginalLatestTarget(persisted);
        assertAll(
            () -> assertEquals(180.0, persisted.getHeightCm()),
            () -> assertEquals(80.0, persisted.getWeightKg()),
            () -> assertEquals("Original Name", persisted.getName()),
            () -> assertEquals(ORIGINAL_CITY, persisted.getCity().getCityId())
        );
    }

    @Test
    void nonNutritionChangesPersistWithoutAddingHistoryOrMovingLatestTarget() {
        ProfileRequest request = request("  Updated Name  ", "updated-profile", "  0499999999  ",
            180.0, 80.0, UPDATED_CITY);

        userService.saveProfile(userId, request);
        flushAndClear();

        User persisted = userRepository.findById(userId).orElseThrow();
        assertEquals(1, history().size());
        assertOriginalLatestTarget(persisted);
        assertAll(
            () -> assertEquals("Updated Name", persisted.getName()),
            () -> assertEquals("updated-profile", persisted.getUsername()),
            () -> assertEquals("0499999999", persisted.getMobile()),
            () -> assertEquals(UPDATED_CITY, persisted.getCity().getCityId()),
            () -> assertEquals(Gender.MALE, persisted.getBioGender()),
            () -> assertEquals(BIRTHDAY, persisted.getDateOfBirth()),
            () -> assertEquals(180.0, persisted.getHeightCm()),
            () -> assertEquals(80.0, persisted.getWeightKg())
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void mobileIsOptionalAndBlankClearsIt(String mobile) {
        userService.saveProfile(userId, request("Original Name", "profile-user", mobile,
            180.0, 80.0, ORIGINAL_CITY));
        flushAndClear();

        assertNull(userRepository.findById(userId).orElseThrow().getMobile());
    }

    @ParameterizedTest
    @CsvSource({"181.0, 80.0, 64.0", "180.0, 81.0, 64.8"})
    void changedHeightOrWeightAddsOneTargetAndPreservesTheOriginalHistory(
            double height, double weight, double expectedProtein) {
        ProfileRequest request = request("Original Name", "profile-user", "0400000000",
            height, weight, ORIGINAL_CITY);

        userService.saveProfile(userId, request);
        flushAndClear();

        User persisted = userRepository.findById(userId).orElseThrow();
        List<NutritionTarget> history = history();
        assertEquals(2, history.size());
        NutritionTarget original = history.stream()
            .filter(target -> ORIGINAL_TIMESTAMP.equals(target.getCalculatedAt())).findFirst().orElseThrow();
        assertOriginalValues(original);
        NutritionTarget latest = persisted.getNutritionTarget();
        assertAll(
            () -> assertEquals(height, persisted.getHeightCm()),
            () -> assertEquals(weight, persisted.getWeightKg()),
            () -> assertTrue(persisted.getLatestNutritionAt().isAfter(ORIGINAL_TIMESTAMP)),
            () -> assertEquals(persisted.getLatestNutritionAt(), latest.getCalculatedAt()),
            () -> assertEquals(userId, latest.getUserId()),
            () -> assertEquals(expectedProtein, latest.getDailyProteinG())
        );

        // Saving the same values again must reuse the newly persisted target as well.
        LocalDateTime calculatedAt = persisted.getLatestNutritionAt();
        userService.saveProfile(userId, request);
        flushAndClear();
        User repeated = userRepository.findById(userId).orElseThrow();
        assertEquals(2, history().size());
        assertEquals(calculatedAt, repeated.getLatestNutritionAt());
        assertEquals(calculatedAt, repeated.getNutritionTarget().getCalculatedAt());
    }

    private void assertOriginalLatestTarget(User persisted) {
        assertEquals(ORIGINAL_TIMESTAMP, persisted.getLatestNutritionAt());
        assertEquals(ORIGINAL_TIMESTAMP, persisted.getNutritionTarget().getCalculatedAt());
        assertOriginalValues(persisted.getNutritionTarget());
    }

    private void assertOriginalValues(NutritionTarget target) {
        assertAll(
            () -> assertEquals(userId, target.getUserId()),
            () -> assertEquals(ORIGINAL_TIMESTAMP, target.getCalculatedAt()),
            () -> assertEquals(2100.0, target.getDailyCalorieIntakeTargetKcal()),
            () -> assertEquals(1470.0, target.getWeeklyCalorieBurnTargetKcal()),
            () -> assertEquals(64.0, target.getDailyProteinG()),
            () -> assertEquals(70.0, target.getDailyFatG()),
            () -> assertEquals(303.5, target.getDailyCarbsG())
        );
    }

    private List<NutritionTarget> history() {
        return targetRepository.findAll().stream()
            .filter(target -> userId.equals(target.getUserId())).toList();
    }

    private Location city(Long id, String name) {
        Location city = new Location();
        city.setCityId(id);
        city.setCountry("Test country");
        city.setCity(name);
        city.setTimezone("Australia/Sydney");
        return locationRepository.saveAndFlush(city);
    }

    private ProfileRequest request(String name, String username, String mobile,
            double height, double weight, Long cityId) {
        return new ProfileRequest(name, username, mobile, Gender.MALE, BIRTHDAY, height, weight, cityId, null);
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {
        @Bean
        PasswordEncoder passwordEncoder() {
            return PasswordEncoderFactories.createDelegatingPasswordEncoder();
        }
    }
}
