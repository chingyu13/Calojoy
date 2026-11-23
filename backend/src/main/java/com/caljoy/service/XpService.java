package com.caljoy.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.model.ActivityLog;
import com.caljoy.model.ActivityReference;
import com.caljoy.model.FoodLog;
import com.caljoy.model.FoodLogItem;
import com.caljoy.model.NutritionTarget;
import com.caljoy.model.User;
import com.caljoy.model.XpTransaction;
import com.caljoy.model.enums.StreakChallengeReward;
import com.caljoy.model.enums.XpSourceType;
import com.caljoy.repository.ActivityLogRepository;
import com.caljoy.repository.FoodLogRepository;
import com.caljoy.repository.LogRepository;
import com.caljoy.repository.NutritionTargetRepository;
import com.caljoy.repository.XpTransactionRepository;

// XP rules: docs/business_logic/3_Food_XP.md, 4_Activity_Log__XP.md
// and 5_Edit_Delete__XP_Recalculation.md
@Service
public class XpService {

    private static final double ACTIVITY_DAILY_CAP = 60.0;

    private final XpTransactionRepository xpTransactionRepository;
    private final FoodLogRepository foodLogRepository;
    private final ActivityLogRepository activityLogRepository;
    private final NutritionTargetRepository nutritionTargetRepository;

    public XpService(
            XpTransactionRepository xpTransactionRepository,
            FoodLogRepository foodLogRepository,
            ActivityLogRepository activityLogRepository,
            NutritionTargetRepository nutritionTargetRepository) {

        this.xpTransactionRepository = xpTransactionRepository;
        this.foodLogRepository = foodLogRepository;
        this.activityLogRepository = activityLogRepository;
        this.nutritionTargetRepository = nutritionTargetRepository;
    }

    @Transactional(readOnly = true)
    public List<XpTransaction> getXpTransactions(
            Long userId) {

        return xpTransactionRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public int getLevel(Long userId) {
        double lifetimeXp = xpTransactionRepository.findByUserIdOrderByCreatedAtDesc(userId)
            .stream()
            .mapToDouble(XpTransaction::getPoints)
            .sum();
        return (int) Math.floor(lifetimeXp / 250) + 1;
    }

    @Transactional(readOnly = true)
    public XpTransaction getLatestXpTransaction(Long userId) {
        return xpTransactionRepository
            .findByUserIdOrderByCreatedAtDesc(userId)
            .stream()
            .findFirst()
            .orElse(null);
    }

    // Sums the day's food and sets the day's single NUTRITION_BONUS row to
    // the current score (0-11). Called after every food add/edit/delete,
    // so the row always matches what is logged now.
    @Transactional
    public void updateNutritionBonus(
            User user,
            LocalDate day) {

        double calories = 0;
        double protein = 0;
        double carbs = 0;
        double fat = 0;

        for (FoodLog foodLog : findLogsOnDay(foodLogRepository, user, day)) {
            for (FoodLogItem item : foodLog.getItems()) {
                calories += item.getCalories();
                protein += item.getProteinG();
                carbs += item.getCarbsG();
                fat += item.getFatG();
            }
        }

        double points = nutritionPoints(
            targetForDay(user, day),
            calories,
            protein,
            carbs,
            fat
        );

        XpTransaction bonus = xpTransactionRepository
            .findByUserIdAndEventDateAndSourceType(
                user.getId(),
                day,
                XpSourceType.NUTRITION_BONUS
            )
            .orElse(null);

        if (bonus == null) {
            if (points == 0) {
                return;
            }
            bonus = newTransaction(user, XpSourceType.NUTRITION_BONUS, day);
        }

        bonus.setPoints(points);
        xpTransactionRepository.save(bonus);
    }

    // A day is scored against the latest target calculated by the end of that
    // day, so a profile change later in the day applies to the whole day.
    // A day before the first target uses the earliest one.
    private NutritionTarget targetForDay(
            User user,
            LocalDate day) {

        return nutritionTargetRepository
            .findFirstByUserIdAndCalculatedAtBeforeOrderByCalculatedAtDesc(
                user.getId(),
                day.plusDays(1).atStartOfDay()
            )
            .or(() -> nutritionTargetRepository
                .findFirstByUserIdOrderByCalculatedAtAsc(user.getId()))
            .orElse(null);
    }

    // 5 XP for calories, 2 each for protein, carbs and fat, when in band.
    private double nutritionPoints(
            NutritionTarget target,
            double calories,
            double protein,
            double carbs,
            double fat) {

        if (target == null) {
            return 0;
        }

        double points = 0;

        if (inBand(calories, target.getDailyCalorieIntakeTargetKcal(), 0.8, 1.1)) {
            points += 5;
        }
        if (inBand(protein, target.getDailyProteinG(), 0.8, 1.4)) {
            points += 2;
        }
        if (inBand(carbs, target.getDailyCarbsG(), 0.8, 1.2)) {
            points += 2;
        }
        if (inBand(fat, target.getDailyFatG(), 0.8, 1.2)) {
            points += 2;
        }

        return points;
    }

    private boolean inBand(
            double value,
            double target,
            double min,
            double max) {

        return value >= target * min && value <= target * max;
    }

    // Works out how much XP each activity on this day should have now
    // (earliest first, until the day reaches 60 XP), then writes only the
    // difference from what it already has:
    //   - a new log gets an ACTIVITY row
    //   - an edited, deleted or moved log gets an ACTIVITY_EDIT row (+ or -)
    @Transactional
    public void updateActivityXp(
            User user,
            LocalDate day) {

        Map<Long, ActivityLog> logsById = new HashMap<>();

        // XP each log should have now
        Map<Long, Double> newPoints = new HashMap<>();
        double dayTotal = 0;

        for (ActivityLog activityLog : findLogsOnDay(activityLogRepository, user, day)) {
            double points = Math.min(
                activityPoints(activityLog),
                ACTIVITY_DAILY_CAP - dayTotal
            );

            logsById.put(activityLog.getId(), activityLog);
            newPoints.put(activityLog.getId(), points);
            dayTotal += points;
        }

        // XP each log already has on this day (includes deleted or moved logs)
        Map<Long, Double> oldPoints = new HashMap<>();

        for (XpTransaction transaction : xpTransactionRepository
                .findByUserIdAndEventDate(user.getId(), day)) {

            ActivityLog activityLog = transaction.getActivityLog();
            if (activityLog == null) {
                continue;
            }

            logsById.put(activityLog.getId(), activityLog);
            oldPoints.merge(activityLog.getId(), transaction.getPoints(), Double::sum);
        }

        for (Long logId : logsById.keySet()) {
            double change = round(
                newPoints.getOrDefault(logId, 0.0)
                - oldPoints.getOrDefault(logId, 0.0)
            );

            if (change == 0) {
                continue;
            }

            XpSourceType sourceType = oldPoints.containsKey(logId)
                ? XpSourceType.ACTIVITY_EDIT
                : XpSourceType.ACTIVITY;

            XpTransaction transaction = newTransaction(user, sourceType, day);
            transaction.setActivityLog(logsById.get(logId));
            transaction.setPoints(change);
            xpTransactionRepository.save(transaction);
        }
    }

    public void updateStreakXp(
        User user,
        LocalDate day,
        Long targetDays) {

        StreakChallengeReward reward = StreakChallengeReward
            .fromTargetDays(targetDays)
            .orElseThrow(() ->
                new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "No XP reward configured for a "
                        + targetDays + "-day streak challenge."
                )
            );

        XpTransaction transaction = newTransaction(
            user,
            XpSourceType.STREAK_CHALLENGE_BONUS,
            day
        );

        transaction.setPoints(reward.getXp());

        xpTransactionRepository.save(transaction);
    }

    // Detail 1 only: min(detail1_value * point_per_unit, max_scored_value)
    private double activityPoints(
            ActivityLog activityLog) {

        ActivityReference reference = activityLog.getActivityReference();

        return Math.min(
            activityLog.getDetail1Value() * reference.getDetail1PointPerUnit(),
            reference.getDetail1MaxScoredValue()
        );
    }

    private <T> List<T> findLogsOnDay(
            LogRepository<T, ?> repository,
            User user,
            LocalDate day) {

        return repository.findByUserIdAndDeletedAtIsNullAndEventAtBetween(
            user.getId(),
            day.atStartOfDay(),
            day.atTime(LocalTime.MAX),
            Pageable.unpaged(Sort.by("eventAt"))
        );
    }

    private XpTransaction newTransaction(
            User user,
            XpSourceType sourceType,
            LocalDate day) {

        XpTransaction transaction = new XpTransaction();
        transaction.setUser(user);
        transaction.setSourceType(sourceType);
        transaction.setEventDate(day);

        return transaction;
    }

    private double round(
            double value) {

        return Math.round(value * 100.0) / 100.0;
    }
}
