package com.caljoy.integration.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import com.caljoy.model.ActivityLog;
import com.caljoy.model.ActivityReference;
import com.caljoy.model.FoodLog;
import com.caljoy.model.FoodLogItem;
import com.caljoy.model.NutritionTarget;
import com.caljoy.model.User;
import com.caljoy.model.XpTransaction;
import com.caljoy.model.enums.NutritionSource;
import com.caljoy.model.enums.XpSourceType;
import com.caljoy.repository.ActivityLogRepository;
import com.caljoy.repository.ActivityReferenceRepository;
import com.caljoy.repository.FoodLogRepository;
import com.caljoy.repository.NutritionTargetRepository;
import com.caljoy.repository.UserRepository;
import com.caljoy.repository.XpTransactionRepository;
import com.caljoy.service.XpService;

@DataJpaTest
@Import(XpService.class)
class XpServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 9, 14);

    @Autowired
    private XpService xpService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NutritionTargetRepository nutritionTargetRepository;

    @Autowired
    private FoodLogRepository foodLogRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private ActivityReferenceRepository activityReferenceRepository;

    @Autowired
    private XpTransactionRepository xpTransactionRepository;

    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setEmail("xp@example.com");
        user.setPassword("password");
        user = userRepository.save(user);
    }

    @Test
    void nutritionBonusIsOneDailyRowThatFollowsTheCurrentFood() {
        // Target: 2000 kcal, 100 g protein, 250 g carbs, 70 g fat
        NutritionTarget target = new NutritionTarget();
        target.setUserId(user.getId());
        target.setCalculatedAt(LocalDateTime.of(2026, 9, 1, 8, 0));
        target.setWeeklyCalorieBurnTargetKcal(2000.0);
        target.setDailyCalorieIntakeTargetKcal(2000.0);
        target.setDailyProteinG(100.0);
        target.setDailyCarbsG(250.0);
        target.setDailyFatG(70.0);
        user.setNutritionTarget(nutritionTargetRepository.save(target));

        // All four in band -> 5 + 2 + 2 + 2
        saveFood(1800, 90, 240, 60);
        xpService.updateNutritionBonus(user, DAY);
        assertEquals(List.of(11.0), pointsOf(XpSourceType.NUTRITION_BONUS));

        // Too many calories now -> loses the 5, same row is adjusted
        FoodLog extra = saveFood(1000, 10, 10, 10);
        xpService.updateNutritionBonus(user, DAY);
        assertEquals(List.of(6.0), pointsOf(XpSourceType.NUTRITION_BONUS));

        // Deleting the extra food brings it back to 11
        extra.setDeletedAt(LocalDateTime.now());
        xpService.updateNutritionBonus(user, DAY);
        assertEquals(List.of(11.0), pointsOf(XpSourceType.NUTRITION_BONUS));
    }

    @Test
    void nutritionBonusUsesTheTargetForThatDay() {
        // 2000 kcal until the evening of DAY, then 3000 kcal from a profile change
        saveTarget(LocalDateTime.of(2026, 9, 13, 8, 0), 2000.0);
        NutritionTarget latest = saveTarget(DAY.atTime(20, 0), 3000.0);
        user.setNutritionTarget(latest);

        // The day before the change is still scored against 2000 kcal
        LocalDate dayBefore = DAY.minusDays(1);
        saveFood(dayBefore, 1800, 90, 240, 60);
        xpService.updateNutritionBonus(user, dayBefore);
        assertEquals(List.of(11.0), pointsOf(dayBefore, XpSourceType.NUTRITION_BONUS));

        // A change later in the day applies to the whole day:
        // 1800 kcal is below 80% of 3000, so the 5 calorie XP is lost
        saveFood(DAY, 1800, 90, 240, 60);
        xpService.updateNutritionBonus(user, DAY);
        assertEquals(List.of(6.0), pointsOf(DAY, XpSourceType.NUTRITION_BONUS));

        // Before the first target, the earliest target is used
        LocalDate beforeFirst = LocalDate.of(2026, 9, 10);
        saveFood(beforeFirst, 1800, 90, 240, 60);
        xpService.updateNutritionBonus(user, beforeFirst);
        assertEquals(List.of(11.0), pointsOf(beforeFirst, XpSourceType.NUTRITION_BONUS));
    }

    @Test
    void activityXpStopsAtSixtyPerDayAndIsAdjustedAfterDelete() {
        // 5 XP per km, at most 25 XP per activity
        ActivityReference walking = new ActivityReference();
        walking.setActivityName("xp_test_walking");
        walking.setDetail1Name("distance");
        walking.setDetail1Unit("km");
        walking.setDetail1PointPerUnit(5.0);
        walking.setDetail1MaxScoredValue(25.0);
        walking.setDetail2PointPerUnit(0.0);
        walking.setDetail2MaxScoredValue(0.0);
        walking = activityReferenceRepository.save(walking);

        // 25 + 25 + 10 (the third one only gets what is left of 60)
        ActivityLog first = saveActivity(walking, 6.0, 8);
        xpService.updateActivityXp(user, DAY);
        saveActivity(walking, 6.0, 9);
        xpService.updateActivityXp(user, DAY);
        saveActivity(walking, 6.0, 10);
        xpService.updateActivityXp(user, DAY);

        assertEquals(List.of(10.0, 25.0, 25.0), pointsOf(XpSourceType.ACTIVITY));
        assertEquals(60.0, totalPoints());

        // Delete the first: it loses 25 and the third gets its full 25
        first.setDeletedAt(LocalDateTime.now());
        xpService.updateActivityXp(user, DAY);

        assertEquals(List.of(-25.0, 15.0), pointsOf(XpSourceType.ACTIVITY_EDIT));
        assertEquals(50.0, totalPoints());
    }

    // Protein, carbs and fat match the target in the first test
    private NutritionTarget saveTarget(
            LocalDateTime calculatedAt,
            double calories) {

        NutritionTarget target = new NutritionTarget();
        target.setUserId(user.getId());
        target.setCalculatedAt(calculatedAt);
        target.setWeeklyCalorieBurnTargetKcal(2000.0);
        target.setDailyCalorieIntakeTargetKcal(calories);
        target.setDailyProteinG(100.0);
        target.setDailyCarbsG(250.0);
        target.setDailyFatG(70.0);

        return nutritionTargetRepository.save(target);
    }

    private FoodLog saveFood(
            double calories,
            double protein,
            double carbs,
            double fat) {

        return saveFood(DAY, calories, protein, carbs, fat);
    }

    private FoodLog saveFood(
            LocalDate day,
            double calories,
            double protein,
            double carbs,
            double fat) {

        FoodLogItem item = new FoodLogItem();
        item.setFoodName("test food");
        item.setWeightG(100.0);
        item.setCalories(calories);
        item.setProteinG(protein);
        item.setCarbsG(carbs);
        item.setFatG(fat);
        item.setNutritionSource(NutritionSource.MANUAL);

        FoodLog foodLog = new FoodLog();
        foodLog.setUser(user);
        foodLog.setEventAt(day.atTime(12, 0));
        foodLog.getItems().add(item);

        return foodLogRepository.save(foodLog);
    }

    private ActivityLog saveActivity(
            ActivityReference reference,
            double km,
            int hour) {

        ActivityLog activityLog = new ActivityLog();
        activityLog.setUser(user);
        activityLog.setActivityReference(reference);
        activityLog.setDetail1Value(km);
        activityLog.setEventAt(DAY.atTime(hour, 0));

        return activityLogRepository.save(activityLog);
    }

    private List<Double> pointsOf(
            XpSourceType sourceType) {

        return pointsOf(DAY, sourceType);
    }

    private List<Double> pointsOf(
            LocalDate day,
            XpSourceType sourceType) {

        return xpTransactionRepository
            .findByUserIdAndEventDate(user.getId(), day)
            .stream()
            .filter(transaction -> transaction.getSourceType() == sourceType)
            .map(XpTransaction::getPoints)
            .sorted()
            .toList();
    }

    private double totalPoints() {
        return xpTransactionRepository
            .findByUserIdAndEventDate(user.getId(), DAY)
            .stream()
            .mapToDouble(XpTransaction::getPoints)
            .sum();
    }
}
