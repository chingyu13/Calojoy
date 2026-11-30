package com.caljoy.demo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.caljoy.demo.DemoPersona.Meal;
import com.caljoy.demo.DemoPersona.Portion;
import com.caljoy.demo.DemoPersona.Streak;
import com.caljoy.demo.DemoPersona.Workout;
import com.caljoy.dto.ProfileRequest;
import com.caljoy.dto.UserRegistrationRequest;
import com.caljoy.model.ActivityLog;
import com.caljoy.model.ActivityReference;
import com.caljoy.model.FoodLog;
import com.caljoy.model.FoodLogItem;
import com.caljoy.model.FoodReference;
import com.caljoy.model.Friendship;
import com.caljoy.model.Location;
import com.caljoy.model.NutritionTarget;
import com.caljoy.model.StreakChallenge;
import com.caljoy.model.User;
import com.caljoy.model.enums.FriendshipStatus;
import com.caljoy.model.enums.NutritionSource;
import com.caljoy.model.enums.StreakChallengeStatus;
import com.caljoy.repository.ActivityLogRepository;
import com.caljoy.repository.ActivityReferenceRepository;
import com.caljoy.repository.FoodLogRepository;
import com.caljoy.repository.FoodReferenceRepository;
import com.caljoy.repository.FriendshipRepository;
import com.caljoy.repository.LocationRepository;
import com.caljoy.repository.NutritionTargetRepository;
import com.caljoy.repository.StreakChallengeRepository;
import com.caljoy.repository.UserRepository;
import com.caljoy.service.CompetitionService;
import com.caljoy.service.UserService;
import com.caljoy.service.XpService;

import jakarta.persistence.EntityManager;

// Creates the demo users in DemoPersonas with history up to now.
// app.demo-seed (env APP_DEMO_SEED):
//   off     - do nothing (default)
//   seed    - only when the demo users don't exist yet
//   refresh - delete the demo users and build them again relative to today
// Logs are written straight to the repositories because the API rejects
// events older than 2 days; XP still goes through XpService.
@Component
public class DemoDataSeeder implements ApplicationRunner {

    static final String DOMAIN = "@demo.calojoy.test";
    static final String PASSWORD = "123456";

    // Jeannie's demo: a 10-day challenge finishes today (+15 XP), plus any small log
    static final double LEVEL_UP_GAP = 20;
    private static final double XP_PER_LEVEL = 250;
    private static final double ACTIVITY_DAILY_CAP = 60;

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private static final String DEMO_USER_IDS =
        "SELECT user_id FROM users WHERE email LIKE '%" + DOMAIN + "'";

    private final String mode;
    private final UserService userService;
    private final UserRepository userRepository;
    private final LocationRepository locationRepository;
    private final FoodReferenceRepository foodReferenceRepository;
    private final ActivityReferenceRepository activityReferenceRepository;
    private final FoodLogRepository foodLogRepository;
    private final ActivityLogRepository activityLogRepository;
    private final NutritionTargetRepository nutritionTargetRepository;
    private final StreakChallengeRepository streakChallengeRepository;
    private final FriendshipRepository friendshipRepository;
    private final XpService xpService;
    private final CompetitionService competitionService;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final EntityManager entityManager;

    public DemoDataSeeder(
            @Value("${app.demo-seed:off}") String mode,
            UserService userService,
            UserRepository userRepository,
            LocationRepository locationRepository,
            FoodReferenceRepository foodReferenceRepository,
            ActivityReferenceRepository activityReferenceRepository,
            FoodLogRepository foodLogRepository,
            ActivityLogRepository activityLogRepository,
            NutritionTargetRepository nutritionTargetRepository,
            StreakChallengeRepository streakChallengeRepository,
            FriendshipRepository friendshipRepository,
            XpService xpService,
            CompetitionService competitionService,
            JdbcTemplate jdbc,
            TransactionTemplate transaction,
            EntityManager entityManager) {

        this.mode = mode;
        this.userService = userService;
        this.userRepository = userRepository;
        this.locationRepository = locationRepository;
        this.foodReferenceRepository = foodReferenceRepository;
        this.activityReferenceRepository = activityReferenceRepository;
        this.foodLogRepository = foodLogRepository;
        this.activityLogRepository = activityLogRepository;
        this.nutritionTargetRepository = nutritionTargetRepository;
        this.streakChallengeRepository = streakChallengeRepository;
        this.friendshipRepository = friendshipRepository;
        this.xpService = xpService;
        this.competitionService = competitionService;
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.entityManager = entityManager;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean refresh = "refresh".equals(mode);
        if (!refresh && (!"seed".equals(mode) || userRepository.existsByEmail("jeannie" + DOMAIN))) {
            return;
        }

        log.info("Seeding demo users ({})", mode);
        // One transaction for delete + seed: if seeding fails half way, the old
        // demo users stay exactly as they were instead of being half rebuilt.
        transaction.executeWithoutResult(status -> {
            if (refresh) {
                deleteDemoUsers();
            }
            new Run().seed();
        });
        log.info("Demo users ready");
    }

    // Joins run()'s transaction, so nothing is deleted unless the new seed commits.
    private void deleteDemoUsers() {
        transaction.executeWithoutResult(status -> {
            String ids = DEMO_USER_IDS;
            // Invitations point at users and activity logs, so they go first. Any invite
            // with a demo user goes; a linked activity log always belongs to a participant.
            String invites = "SELECT invitation_id FROM invitations WHERE requester_id IN (" + ids + ") "
                + "OR receiver_id IN (" + ids + ")";
            jdbc.update("DELETE FROM invitation_photos WHERE invitation_id IN (" + invites + ")");
            jdbc.update("DELETE FROM invitations WHERE requester_id IN (" + ids + ") "
                + "OR receiver_id IN (" + ids + ")");
            jdbc.update("DELETE FROM xp_transaction WHERE user_id IN (" + ids + ")");
            jdbc.update("DELETE FROM food_log_item WHERE food_log_id IN "
                + "(SELECT food_log_id FROM food_log WHERE user_id IN (" + ids + "))");
            jdbc.update("DELETE FROM food_log WHERE user_id IN (" + ids + ")");
            jdbc.update("DELETE FROM activity_log WHERE user_id IN (" + ids + ")");
            jdbc.update("DELETE FROM streak_challenge WHERE user_id IN (" + ids + ")");
            jdbc.update("DELETE FROM friendships WHERE requester_id IN (" + ids + ") "
                + "OR receiver_id IN (" + ids + ")");
            jdbc.update("DELETE FROM current_group WHERE user_id IN (" + ids + ")");
            jdbc.update("DELETE FROM quest_target WHERE user_id IN (" + ids + ")");
            jdbc.update("UPDATE users SET latest_nutrition_at = NULL WHERE user_id IN (" + ids + ")");
            jdbc.update("DELETE FROM user_nutrition_target WHERE user_id IN (" + ids + ")");
            jdbc.update("DELETE FROM users WHERE user_id IN (" + ids + ")");
        });
    }

    // One seeding pass; holds the lookups and "now" so every user shares them.
    private class Run {

        final LocalDateTime now = LocalDateTime.now();
        final LocalDate today = now.toLocalDate();
        final Map<String, FoodReference> foods = foodReferenceRepository.findAll().stream()
            .collect(Collectors.toMap(FoodReference::getFoodName, Function.identity()));
        final Map<String, ActivityReference> activities = activityReferences();
        final List<Location> cities = locationRepository.findAll();
        final Map<String, User> users = new HashMap<>();
        final Map<String, LocalDate> joined = new HashMap<>();

        void seed() {
            for (DemoPersona persona : DemoPersonas.all()) {
                seedPersona(persona);
                sync();
            }
            seedFriendships();
            backdateCreatedAt();
            regroupThisWeek();
        }

        // Every service and repository call used to commit on its own. Inside the one
        // refresh transaction, write out and forget the entities at the same points,
        // so the JDBC statements below see them and nothing stale is flushed later.
        private void sync() {
            entityManager.flush();
            entityManager.clear();
        }

        // Production never ran ACTIVITY_REFERENCE.sql again, so add pickleball here.
        private Map<String, ActivityReference> activityReferences() {
            Map<String, ActivityReference> byName = activityReferenceRepository.findAll().stream()
                .collect(Collectors.toMap(ActivityReference::getActivityName, Function.identity()));

            if (!byName.containsKey("pickleball")) {
                ActivityReference pickleball = new ActivityReference();
                pickleball.setActivityName("pickleball");
                pickleball.setDetail1Name("duration");
                pickleball.setDetail1Unit("minutes");
                pickleball.setDetail1PointPerUnit(0.5);
                pickleball.setDetail1MaxScoredValue(180.0);
                pickleball.setDetail2Name("player_mode");
                pickleball.setDetail2Unit("people");
                pickleball.setDetail2PointPerUnit(0.0);
                pickleball.setDetail2MaxScoredValue(0.0);
                byName.put("pickleball", activityReferenceRepository.save(pickleball));
            }
            return byName;
        }

        private void seedPersona(DemoPersona persona) {
            Random random = new Random(persona.key.hashCode());
            LocalDate joinDate = today.minusDays(persona.joinedDaysAgo);
            User user = createUser(persona, joinDate, random);
            List<NutritionTarget> targets = nutritionTargetRepository
                .findByUserIdOrderByCalculatedAtAsc(user.getId());

            // A streak needs a log every day it ran, and a failed one a day without.
            Set<LocalDate> mustLog = new HashSet<>();
            Set<LocalDate> mustSkip = new HashSet<>();
            for (Streak streak : persona.streaks) {
                LocalDate start = today.minusDays(streak.startDaysAgo());
                LocalDate end = switch (streak.status()) {
                    case COMPLETED -> start.plusDays(streak.target() - 1);
                    case ONGOING -> today.minusDays(1);
                    case FAILED -> start.plusDays(streak.activeDays() - 1);
                };
                start.datesUntil(end.plusDays(1)).forEach(mustLog::add);
                if (streak.status() == StreakChallengeStatus.FAILED) {
                    mustSkip.add(end.plusDays(1));
                }
            }

            TreeSet<LocalDate> loggedDays = new TreeSet<>();
            for (int day = 0; day <= persona.joinedDaysAgo; day++) {
                LocalDate date = joinDate.plusDays(day);
                if (mustSkip.contains(date) || (persona.restsToday && date.equals(today))) {
                    continue;
                }
                boolean forced = mustLog.contains(date);

                List<Meal> meals = forced || random.nextDouble() < persona.foodChance.at(day, date)
                    ? persona.meals.on(day, random)
                    : List.of();
                List<Workout> workouts = persona.workouts.on(day, date, random);

                boolean ate = saveMeals(user, persona, date, meals,
                    persona.appetite.at(day, random), targetOn(targets, date), random, forced);
                boolean moved = saveWorkouts(user, date, workouts, random);

                if (ate) {
                    xpService.updateNutritionBonus(user, date);
                }
                if (moved) {
                    xpService.updateActivityXp(user, date);
                }
                if (ate || moved) {
                    loggedDays.add(date);
                }
                sync();
            }

            for (Streak streak : persona.streaks) {
                saveStreak(user, streak, loggedDays);
            }
            if (persona.readyToLevelUp) {
                topUpToNearNextLevel(user, joinDate, mustSkip);
            }
        }

        // Adds cycling on the earliest days without any activity until lifetime XP
        // sits LEVEL_UP_GAP below the next level, so one log in the demo levels up.
        // Early days keep the extra XP out of this week's league.
        private void topUpToNearNextLevel(User user, LocalDate joinDate, Set<LocalDate> mustSkip) {
            ActivityReference cycling = activities.get("cycling");
            sync();
            Set<LocalDate> active = new HashSet<>(jdbc.queryForList(
                "SELECT DISTINCT CAST(event_at AS DATE) FROM activity_log WHERE user_id = ?",
                LocalDate.class, user.getId()));

            double needed = xpToNearNextLevel(user);
            for (LocalDate date = joinDate; needed > 0.05 && date.isBefore(today.minusDays(7)); date = date.plusDays(1)) {
                if (active.contains(date) || mustSkip.contains(date)) {
                    continue;
                }
                double points = Math.min(needed, ACTIVITY_DAILY_CAP);
                ActivityLog ride = new ActivityLog();
                ride.setUser(user);
                ride.setActivityReference(cycling);
                ride.setDetail1Value(Math.round(points / cycling.getDetail1PointPerUnit() * 100) / 100.0);
                ride.setDetail2Value(Math.round(points / cycling.getDetail1PointPerUnit() * 2.5 * 10) / 10.0);
                ride.setEventAt(date.atTime(7, 0));
                activityLogRepository.save(ride);
                xpService.updateActivityXp(user, date);
                needed = xpToNearNextLevel(user);
            }
        }

        private double xpToNearNextLevel(User user) {
            sync();
            Double lifetime = jdbc.queryForObject(
                "SELECT COALESCE(SUM(points), 0) FROM xp_transaction WHERE user_id = ?", Double.class, user.getId());
            double toNext = XP_PER_LEVEL - (lifetime % XP_PER_LEVEL);
            double needed = toNext - LEVEL_UP_GAP;
            return needed < 0 ? needed + XP_PER_LEVEL : needed;
        }

        private User createUser(DemoPersona persona, LocalDate joinDate, Random random) {
            User user = userService.createUser(
                new UserRegistrationRequest(persona.key + DOMAIN, PASSWORD));
            Location city = persona.city == null
                ? cities.get(random.nextInt(cities.size()))
                : cities.stream()
                    .filter(location -> location.getCity().equals(persona.city))
                    .findFirst()
                    .orElseThrow();

            for (double weightKg : persona.weightsKg) {
                user = userService.saveProfile(user.getId(), new ProfileRequest(
                    persona.name, persona.key, null, persona.gender, persona.dateOfBirth,
                    persona.heightCm, weightKg, city.getCityId(), persona.goal));
                sync();
            }

            // Move each target back to when that weight was entered. The user row
            // points at the latest target, so let go of it while they move.
            LocalDateTime joinedAt = joinDate.atTime(9, 0);
            List<NutritionTarget> targets = nutritionTargetRepository
                .findByUserIdOrderByCalculatedAtAsc(user.getId());
            jdbc.update("UPDATE users SET latest_nutrition_at = NULL WHERE user_id = ?", user.getId());

            LocalDateTime calculatedAt = joinedAt;
            for (int i = 0; i < targets.size(); i++) {
                calculatedAt = joinedAt.plusMinutes(5)
                    .plusDays((long) i * persona.joinedDaysAgo / targets.size());
                jdbc.update(
                    "UPDATE user_nutrition_target SET calculated_at = ? "
                        + "WHERE user_id = ? AND calculated_at = ?",
                    calculatedAt, user.getId(), targets.get(i).getCalculatedAt());
            }
            jdbc.update(
                "UPDATE users SET latest_nutrition_at = ?, created_at = ?, updated_at = ? WHERE user_id = ?",
                calculatedAt, joinedAt, calculatedAt, user.getId());
            // Straight to the column: the avatar API only allows what the level has unlocked
            jdbc.update("UPDATE users SET avatar = ? WHERE user_id = ?", persona.avatar, user.getId());
            sync();

            users.put(persona.key, user);
            joined.put(persona.key, joinDate);
            return user;
        }

        // Same choice as XpService: latest target by the end of the day, else the first.
        private NutritionTarget targetOn(List<NutritionTarget> targets, LocalDate date) {
            NutritionTarget target = targets.get(0);
            for (NutritionTarget candidate : targets) {
                if (candidate.getCalculatedAt().isBefore(date.plusDays(1).atStartOfDay())) {
                    target = candidate;
                }
            }
            return target;
        }

        // Scales the whole day to appetite x target, then drops the meals this
        // person didn't bother to log. Returns whether anything was saved.
        private boolean saveMeals(
                User user,
                DemoPersona persona,
                LocalDate date,
                List<Meal> meals,
                double appetite,
                NutritionTarget target,
                Random random,
                boolean forced) {

            double plannedKcal = meals.stream()
                .flatMap(meal -> meal.portions().stream())
                .mapToDouble(portion -> per100g(portion)[0] * portion.grams() / 100)
                .sum();
            double scale = plannedKcal == 0
                ? 1
                : target.getDailyCalorieIntakeTargetKcal() * appetite / plannedKcal;

            boolean saved = false;
            for (Meal meal : meals) {
                boolean logged = random.nextDouble() < persona.slotChance.getOrDefault(meal.slot(), 1.0);
                // a forced day keeps at least its last meal
                if (!logged && !(forced && !saved && meal == meals.get(meals.size() - 1))) {
                    continue;
                }
                LocalDateTime eventAt = date.atTime(meal.time()).plusMinutes(random.nextInt(30) - 10);
                if (!eventAt.isBefore(now)) {
                    continue;
                }

                FoodLog foodLog = new FoodLog();
                foodLog.setUser(user);
                foodLog.setEventAt(eventAt);
                for (Portion portion : meal.portions()) {
                    foodLog.getItems().add(item(portion, scale));
                }
                foodLogRepository.save(foodLog);
                saved = true;
            }
            return saved;
        }

        private FoodLogItem item(Portion portion, double scale) {
            double grams = Math.max(5, Math.round(portion.grams() * scale / 5) * 5);
            double[] per100g = per100g(portion);
            FoodReference reference = foods.get(portion.food());

            FoodLogItem item = new FoodLogItem();
            item.setFoodReference(reference);
            item.setFoodName(portion.food());
            item.setWeightG(grams);
            item.setCalories(round(per100g[0] * grams / 100));
            item.setProteinG(round(per100g[1] * grams / 100));
            item.setCarbsG(round(per100g[2] * grams / 100));
            item.setFatG(round(per100g[3] * grams / 100));
            item.setNutritionSource(reference == null ? NutritionSource.MANUAL : NutritionSource.DB);
            return item;
        }

        private double[] per100g(Portion portion) {
            FoodReference reference = foods.get(portion.food());
            if (reference == null) {
                double[] custom = DemoPersonas.CUSTOM_FOODS.get(portion.food());
                if (custom == null) {
                    throw new IllegalStateException("Unknown demo food: " + portion.food());
                }
                return custom;
            }
            return new double[] {
                reference.getKcalPer100g(),
                reference.getProteinGPer100g(),
                reference.getCarbsGPer100g(),
                reference.getFatGPer100g()
            };
        }

        private boolean saveWorkouts(User user, LocalDate date, List<Workout> workouts, Random random) {
            boolean saved = false;
            for (Workout workout : workouts) {
                LocalDateTime eventAt = date.atTime(workout.time()).plusMinutes(random.nextInt(15));
                if (!eventAt.isBefore(now)) {
                    continue;
                }
                ActivityReference reference = activities.get(workout.activity());
                if (reference == null) {
                    throw new IllegalStateException("Unknown demo activity: " + workout.activity());
                }

                ActivityLog activityLog = new ActivityLog();
                activityLog.setUser(user);
                activityLog.setActivityReference(reference);
                activityLog.setDetail1Value(workout.detail1());
                activityLog.setDetail2Value(workout.detail2());
                activityLog.setNotes(workout.notes());
                activityLog.setEventAt(eventAt);
                activityLogRepository.save(activityLog);
                saved = true;
            }
            return saved;
        }

        private void saveStreak(User user, Streak streak, TreeSet<LocalDate> loggedDays) {
            LocalDate start = today.minusDays(streak.startDaysAgo());

            StreakChallenge challenge = new StreakChallenge();
            challenge.setUser(user);
            challenge.setStartedAt(start);
            challenge.setAppStreakTarget(streak.target());
            challenge.setStatus(streak.status());

            switch (streak.status()) {
                case COMPLETED -> {
                    LocalDate completedAt = start.plusDays(streak.target() - 1);
                    challenge.setAppLastActiveDate(completedAt);
                    challenge.setCompletedAt(completedAt);
                    xpService.updateStreakXp(user, completedAt, streak.target());
                }
                case ONGOING -> challenge.setAppLastActiveDate(loggedDays.floor(today));
                case FAILED -> challenge.setAppLastActiveDate(start.plusDays(streak.activeDays() - 1));
            }
            streakChallengeRepository.save(challenge);
        }

        private void seedFriendships() {
            for (String[] pair : DemoPersonas.FRIENDSHIPS) {
                Friendship friendship = new Friendship();
                friendship.setRequester(users.get(pair[0]));
                friendship.setReceiver(users.get(pair[1]));
                friendship.setStatus(FriendshipStatus.valueOf(pair[2]));
                friendship = friendshipRepository.save(friendship);
                sync();

                // a couple of days after the later of the two joined
                LocalDate later = joined.get(pair[0]).isAfter(joined.get(pair[1]))
                    ? joined.get(pair[0])
                    : joined.get(pair[1]);
                LocalDateTime sentAt = later.plusDays(2).atTime(20, 0);
                if (sentAt.isAfter(now)) {
                    sentAt = now.minusHours(1);
                }
                jdbc.update(
                    "UPDATE friendships SET created_at = ?, status_update_at = ? WHERE friendship_id = ?",
                    sentAt,
                    friendship.getStatus() == FriendshipStatus.PENDING ? null : sentAt.plusHours(3),
                    friendship.getFriendshipId());
            }
        }

        // The rows were written now; make them look like they were logged at the
        // time (the friends feed and XP history read created_at).
        private void backdateCreatedAt() {
            String ids = DEMO_USER_IDS;
            jdbc.update("UPDATE food_log SET created_at = event_at, updated_at = event_at "
                + "WHERE user_id IN (" + ids + ")");
            jdbc.update("UPDATE activity_log SET created_at = event_at, updated_at = event_at "
                + "WHERE user_id IN (" + ids + ")");
            jdbc.update("""
                UPDATE xp_transaction x SET created_at = COALESCE(
                    (SELECT a.event_at FROM activity_log a
                        WHERE a.activity_log_id = x.activity_log_id),
                    (SELECT MAX(f.event_at) FROM food_log f
                        WHERE f.user_id = x.user_id AND CAST(f.event_at AS DATE) = x.event_date),
                    CAST(x.event_date AS TIMESTAMP))
                WHERE x.user_id IN (""" + ids + ")");
        }

        // This week's groups were made before the demo users existed; make them again.
        private void regroupThisWeek() {
            sync();
            competitionService.regroupNow();
        }

        private double round(double value) {
            return Math.round(value * 10) / 10.0;
        }
    }
}
