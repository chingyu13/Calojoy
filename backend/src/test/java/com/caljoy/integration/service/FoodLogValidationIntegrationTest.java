package com.caljoy.integration.service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.dto.FoodLogItemRequest;
import com.caljoy.dto.FoodLogRequest;
import com.caljoy.dto.FoodLogResponse;
import com.caljoy.model.NutritionTarget;
import com.caljoy.model.User;
import com.caljoy.model.enums.NutritionSource;
import com.caljoy.model.enums.XpSourceType;
import com.caljoy.repository.FoodLogRepository;
import com.caljoy.repository.NutritionTargetRepository;
import com.caljoy.repository.UserRepository;
import com.caljoy.repository.XpTransactionRepository;
import com.caljoy.service.LogService;
import com.caljoy.service.StreakChallengeService;
import com.caljoy.service.UserService;
import com.caljoy.service.XpService;

@DataJpaTest
@Import({LogService.class, UserService.class, XpService.class, StreakChallengeService.class,
    FoodLogValidationIntegrationTest.TestConfig.class})
class FoodLogValidationIntegrationTest {

    @Autowired private LogService logService;
    @Autowired private UserRepository userRepository;
    @Autowired private FoodLogRepository foodLogRepository;
    @Autowired private NutritionTargetRepository targetRepository;
    @Autowired private XpTransactionRepository xpRepository;
    @Autowired private TestEntityManager entityManager;

    private Long userId;
    private Long originalLogId;
    private LocalDateTime originalTime;

    @BeforeEach
    void setUp() {
        originalTime = LocalDateTime.now().minusHours(1).withNano(0);
        User user = user("food-validation@example.com");
        userId = user.getId();
        NutritionTarget target = new NutritionTarget();
        target.setUserId(userId);
        target.setCalculatedAt(originalTime.minusDays(1));
        target.setDailyCalorieIntakeTargetKcal(2000.0);
        target.setWeeklyCalorieBurnTargetKcal(1400.0);
        target.setDailyProteinG(100.0);
        target.setDailyCarbsG(250.0);
        target.setDailyFatG(70.0);
        targetRepository.saveAndFlush(target);
        user.setLatestNutritionAt(target.getCalculatedAt());
        user.setNutritionTarget(target);
        entityManager.flush();

        originalLogId = logService.createFoodLog(userId, new FoodLogRequest(originalTime, null,
            List.of(new FoodLogItemRequest(null, "Original meal", 500.0, 1800.0,
                90.0, 240.0, 60.0, NutritionSource.MANUAL)))).getId();
        flushAndClear();
        assertEquals(List.of(11.0), ledger().stream().map(LedgerEntry::points).toList());
    }

    @ParameterizedTest
    @NullAndEmptySource
    void rejectedCreateLeavesFoodItemsAndXpLedgerUnchanged(List<FoodLogItemRequest> items) {
        DatabaseState before = state();

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
            () -> logService.createFoodLog(userId, new FoodLogRequest(originalTime, null, items)));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("At least one food item is required.", error.getReason());
        flushAndClear();
        assertEquals(before, state());
    }

    @ParameterizedTest
    @NullAndEmptySource
    void rejectedUpdatePreservesOriginalFoodItemsTimestampsAndXp(List<FoodLogItemRequest> items) {
        DatabaseState before = state();

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
            () -> logService.updateFoodLog(userId, originalLogId,
                new FoodLogRequest(originalTime.plusMinutes(10), null, items)));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("At least one food item is required.", error.getReason());
        flushAndClear();
        assertEquals(before, state());
    }

    @Test
    void validSingleItemStillPersistsAndPreservesTheExistingMeal() {
        DatabaseState before = state();

        Long newId = logService.createFoodLog(userId, new FoodLogRequest(originalTime, null,
            List.of(new FoodLogItemRequest(null, "Additional meal", 50.0, 100.0,
                5.0, 10.0, 1.0, NutritionSource.MANUAL)))).getId();
        flushAndClear();

        DatabaseState after = state();
        FoodLogResponse saved = FoodLogResponse.from(foodLogRepository.findById(newId).orElseThrow());
        assertEquals(before.logCount() + 1, after.logCount());
        assertEquals(before.itemCount() + 1, after.itemCount());
        assertEquals(before.original(), after.original());
        assertEquals(before.ledger(), after.ledger());
        assertEquals(1, saved.foodLogItems().size());
        var item = saved.foodLogItems().get(0);
        assertAll(
            () -> assertNotNull(item.id()),
            () -> assertEquals("Additional meal", item.foodName()),
            () -> assertEquals(50.0, item.weightG()),
            () -> assertEquals(100.0, item.calories()),
            () -> assertEquals(5.0, item.proteinG()),
            () -> assertEquals(10.0, item.carbsG()),
            () -> assertEquals(1.0, item.fatG()),
            () -> assertEquals(NutritionSource.MANUAL, item.nutritionSource()),
            () -> assertEquals("100.0", saved.totalCalories()),
            () -> assertEquals(originalTime, saved.eventAt()),
            () -> assertEquals(null, saved.deletedAt())
        );
    }

    @Test
    void anotherUserCannotReplaceItemsAndRejectionLeavesStateUnchanged() {
        Long otherUserId = user("food-validation-other@example.com").getId();
        flushAndClear();
        DatabaseState before = state();

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
            () -> logService.updateFoodLog(otherUserId, originalLogId,
                new FoodLogRequest(originalTime, null, List.of())));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        assertEquals("Food log not found.", error.getReason());
        flushAndClear();
        assertEquals(before, state());
    }

    @Test
    void expiredOriginalLogStillCannotBeUpdatedAndKeepsItsItems() {
        // Seed an expired original; the replacement event itself is inside the permitted window.
        foodLogRepository.findById(originalLogId).orElseThrow().setEventAt(originalTime.minusDays(3));
        flushAndClear();
        DatabaseState before = state();

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
            () -> logService.updateFoodLog(userId, originalLogId,
                new FoodLogRequest(originalTime, null, List.of())));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("This record can no longer be edited.", error.getReason());
        flushAndClear();
        assertEquals(before, state());
    }

    private User user(String email) {
        User user = new User();
        user.setEmail(email);
        user.setPassword("unused-test-password");
        return userRepository.saveAndFlush(user);
    }

    private DatabaseState state() {
        return new DatabaseState(foodLogRepository.count(),
            entityManager.getEntityManager().createQuery("select count(i) from FoodLogItem i", Long.class)
                .getSingleResult(),
            xpRepository.count(),
            entityManager.getEntityManager().createQuery("select count(s) from StreakChallenge s", Long.class)
                .getSingleResult(),
            FoodLogResponse.from(foodLogRepository.findById(originalLogId).orElseThrow()), ledger());
    }

    private List<LedgerEntry> ledger() {
        return xpRepository.findByUserIdAndEventDate(userId, originalTime.toLocalDate()).stream()
            .map(row -> new LedgerEntry(row.getId(), row.getSourceType(), row.getPoints(),
                row.getEventDate(), row.getCreatedAt()))
            .sorted(Comparator.comparing(LedgerEntry::id)).toList();
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private record LedgerEntry(Long id, XpSourceType source, Double points,
            LocalDate day, LocalDateTime createdAt) {}

    private record DatabaseState(long logCount, long itemCount, long xpCount, long streakCount,
            FoodLogResponse original, List<LedgerEntry> ledger) {}

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {
        @Bean
        PasswordEncoder passwordEncoder() {
            return PasswordEncoderFactories.createDelegatingPasswordEncoder();
        }
    }
}
