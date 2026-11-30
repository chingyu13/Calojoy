package com.caljoy.integration.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

import java.sql.Connection;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.caljoy.competition.CompetitionGroupMatcher;
import com.caljoy.demo.DemoDataSeeder;
import com.caljoy.dto.ProfileRequest;
import com.caljoy.dto.UserRegistrationRequest;
import com.caljoy.model.User;
import com.caljoy.model.enums.Gender;
import com.caljoy.model.enums.NutritionGoal;
import com.caljoy.repository.*;
import com.caljoy.service.CompetitionService;
import com.caljoy.service.UserService;
import com.caljoy.service.XpService;

import jakarta.persistence.EntityManager;

/**
 * Runs the public seeder with real services, repositories and foreign keys.
 * There is deliberately no outer test transaction: the seeder commits (or rolls
 * back) its own single delete-and-seed transaction.
 * JDBC assertions observe committed rows rather than a stale persistence context.
 */
@DataJpaTest(showSql = false, properties = {
    "debug=false", "logging.level.root=INFO", "logging.level.org.hibernate.SQL=OFF"
})
@Import({UserService.class, XpService.class, CompetitionService.class,
    CompetitionGroupMatcher.class, DemoDataSeederIntegrationTest.TestConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class DemoDataSeederIntegrationTest {

    private static final String DATABASE = "jdbc:h2:mem:demo_seeder_integration";
    private static final LocalDate TODAY = LocalDate.of(2026, 10, 19);
    private static final LocalDateTime NOON = TODAY.atTime(12, 0);
    private static final List<String> DEMO_KEYS = List.of(
        "jeannie", "kelvin", "harish", "winston",
        "lebron", "jordan", "doraemon", "ronald", "trump", "santa", "mario", "spongebob",
        "barbie", "gates", "timcook", "mrbeast", "pooh", "killua", "luffy");
    // Dependency order also handles the circular users/latest-nutrition FK below.
    private static final List<String> CHILD_TABLES = List.of(
        "invitation_photos", "invitations", "xp_transaction", "food_log_item", "food_log", "activity_log", "streak_challenge",
        "friendships", "current_group", "quest_target", "quest");

    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired EntityManager entityManager;
    @Autowired UserService userService;
    @Autowired XpService xpService;
    @Autowired CompetitionService competitionService;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired UserRepository users;
    @Autowired LocationRepository locations;
    @Autowired FoodReferenceRepository foods;
    @Autowired ActivityReferenceRepository activities;
    @Autowired FoodLogRepository foodLogs;
    @Autowired ActivityLogRepository activityLogs;
    @Autowired NutritionTargetRepository nutritionTargets;
    @Autowired StreakChallengeRepository streaks;
    @Autowired FriendshipRepository friendships;

    @DynamicPropertySource
    static void isolatedDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url",
            () -> DATABASE + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE");
        properties.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        properties.add("spring.sql.init.mode", () -> "never");
    }

    @BeforeEach
    void emptyDedicatedDatabase() throws Exception {
        assertDedicatedDatabase();
        cleanDatabase();
    }

    @AfterEach
    void removeCommittedFixtures() throws Exception {
        assertDedicatedDatabase();
        cleanDatabase();
    }

    @ParameterizedTest
    @ValueSource(strings = {"off", "unknown-mode"})
    void disabledModeLeavesExistingUsersUntouchedWithoutReferenceFixtures(String mode) {
        userService.createUser(new UserRegistrationRequest("ordinary@example.com", "password123"));
        Map<String, List<Map<String, Object>>> before = databaseState();

        run(mode, NOON);

        assertEquals(before, databaseState());
        assertEquals(0, count("SELECT COUNT(*) FROM location"));
        assertEquals(0, count("SELECT COUNT(*) FROM activity_reference"));
    }

    @Test
    void existingJeannieMakesSeedANoOpEvenWithoutOtherDemoUsersOrReferences() {
        userService.createUser(new UserRegistrationRequest("jeannie@demo.calojoy.test", "existing-password"));
        Map<String, List<Map<String, Object>>> before = databaseState();

        run("seed", NOON);

        assertEquals(before, databaseState());
        assertEquals(1, users.count());
    }

    @Test
    void initialSeedPersistsHistoricalDataAndARepeatedSeedChangesNothing() {
        referenceFixtures();
        jdbc.update("DELETE FROM activity_reference WHERE activity_name = 'pickleball'");

        run("seed", NOON);

        assertDemoHistory(NOON);
        assertEquals(0.5, jdbc.queryForObject(
            "SELECT detail1_point_per_unit FROM activity_reference WHERE activity_name = 'pickleball'", Double.class));
        assertEquals(180.0, jdbc.queryForObject(
            "SELECT detail1_max_scored_value FROM activity_reference WHERE activity_name = 'pickleball'", Double.class));
        assertEquals(1, count("SELECT COUNT(*) FROM activity_reference WHERE activity_name = 'pickleball'"));
        Map<String, List<Map<String, Object>>> before = databaseState();

        // A later invocation must not move dates, issue more XP or regroup users.
        run("seed", NOON.plusWeeks(1));

        assertEquals(before, databaseState());
    }

    @Test
    void refreshReplacesDemoDependenciesAndPreservesRegularUsersAndQuestTargets() {
        referenceFixtures();
        jdbc.update("UPDATE activity_reference SET detail1_point_per_unit = 0.75 WHERE activity_name = 'pickleball'");
        User regular = regularUser("regular", true);
        User other = regularUser("other", false);
        run("seed", NOON.minusDays(1));
        List<Long> oldDemoIds = demoIds();
        long oldJeannie = userId("jeannie");
        regularDependencies(regular.getId(), other.getId(), oldJeannie);
        Map<String, List<Map<String, Object>>> before = regularState(regular.getId(), other.getId());
        long oldGroup = jdbc.queryForObject(
            "SELECT group_id FROM current_group WHERE user_id = ?", Long.class, regular.getId());

        run("refresh", NOON);

        assertDemoHistory(NOON);
        assertTrue(Collections.disjoint(oldDemoIds, demoIds()));
        assertEquals(21, users.count());
        assertEquals(before, regularState(regular.getId(), other.getId()));
        assertEquals(0, count("SELECT COUNT(*) FROM quest_target WHERE user_id = ?", oldJeannie));
        assertEquals(0, count("SELECT COUNT(*) FROM friendships WHERE requester_id = ? OR receiver_id = ?",
            oldJeannie, oldJeannie));
        assertEquals(1, count("SELECT COUNT(*) FROM quest"));
        assertEquals(1, count("SELECT COUNT(*) FROM quest_target"));
        assertEquals(20, count("SELECT COUNT(*) FROM current_group"));
        assertEquals(0, count("SELECT COUNT(*) FROM current_group WHERE user_id = ?", other.getId()));
        // Refresh intentionally regroups everyone; the ordinary user's old week is retained.
        assertEquals(oldGroup, jdbc.queryForObject(
            "SELECT last_group_id FROM current_group WHERE user_id = ?", Long.class, regular.getId()));
        assertEquals(0.75, jdbc.queryForObject(
            "SELECT detail1_point_per_unit FROM activity_reference WHERE activity_name = 'pickleball'", Double.class));
        assertEquals(1, count("SELECT COUNT(*) FROM activity_reference WHERE activity_name = 'pickleball'"));
    }

    // F4: a real member who invited a demo user (with a photo and the demo's activity
    // log attached) used to make refresh hit foreign keys and fail on startup.
    @Test
    void refreshRemovesInvitationsWithDemoUsersAndKeepsRegularOnes() {
        referenceFixtures();
        User regular = regularUser("regular", true);
        User other = regularUser("other", false);
        run("seed", NOON.minusDays(1));
        long jeannie = userId("jeannie");
        long demoActivity = jdbc.queryForObject(
            "SELECT MIN(activity_log_id) FROM activity_log WHERE user_id = ?", Long.class, jeannie);

        long withDemo = invitation(regular.getId(), jeannie, jeannie, demoActivity);
        jdbc.update("INSERT INTO invitation_photos (invitation_id, content_type, data) VALUES (?, 'image/png', ?)",
            withDemo, new byte[] {1, 2, 3});
        invitation(jeannie, regular.getId(), null, null);
        long regularOnly = invitation(regular.getId(), other.getId(), null, null);

        run("refresh", NOON);

        assertDemoHistory(NOON);
        assertEquals(List.of(regularOnly), jdbc.queryForList("SELECT invitation_id FROM invitations", Long.class));
        assertEquals(0, count("SELECT COUNT(*) FROM invitation_photos"));
    }

    private long invitation(long requester, long receiver, Long completedBy, Long activityLog) {
        jdbc.update("""
            INSERT INTO invitations (requester_id, receiver_id, type, title, plan_date, status,
                has_photo, completed_by, activity_log_id, created_at)
            VALUES (?, ?, 'ACTIVITY', 'Walk', ?, ?, ?, ?, ?, ?)
            """, requester, receiver, TODAY, completedBy == null ? "INVITED" : "COMPLETED",
            completedBy != null, completedBy, activityLog, NOON.minusHours(3));
        return jdbc.queryForObject("SELECT MAX(invitation_id) FROM invitations", Long.class);
    }

    private void assertDemoHistory(LocalDateTime now) {
        Set<String> emails = jdbc.queryForList(
            "SELECT email FROM users WHERE email LIKE '%@demo.calojoy.test'", String.class).stream().collect(Collectors.toSet());
        assertEquals(DEMO_KEYS.stream().map(key -> key + "@demo.calojoy.test").collect(Collectors.toSet()), emails);
        assertEquals(0, count("""
            SELECT COUNT(*) FROM users u WHERE email LIKE '%@demo.calojoy.test'
              AND (name IS NULL OR city_id IS NULL OR goal IS NULL OR latest_nutrition_at IS NULL)
            """));
        assertTrue(passwordEncoder.matches("123456", users.findById(userId("jeannie")).orElseThrow().getPassword()));

        long winston = userId("winston");
        LocalDateTime joined = now.toLocalDate().minusDays(42).atTime(9, 0);
        List<LocalDateTime> targetDates = List.of(joined.plusMinutes(5), joined.plusDays(10).plusMinutes(5),
            joined.plusDays(21).plusMinutes(5), joined.plusDays(31).plusMinutes(5));
        assertEquals(targetDates, jdbc.query("""
            SELECT calculated_at FROM user_nutrition_target WHERE user_id = ? ORDER BY calculated_at
            """, (row, index) -> row.getTimestamp(1).toLocalDateTime(), winston));
        assertEquals(List.of(1845.0, 1830.0, 1814.0, 1804.0), jdbc.queryForList("""
            SELECT daily_calorie_intake_target_kcal FROM user_nutrition_target
            WHERE user_id = ? ORDER BY calculated_at
            """, Double.class, winston));
        assertEquals(targetDates.get(3), jdbc.queryForObject(
            "SELECT latest_nutrition_at FROM users WHERE user_id = ?", LocalDateTime.class, winston));
        assertEquals(joined, jdbc.queryForObject(
            "SELECT created_at FROM users WHERE user_id = ?", LocalDateTime.class, winston));
        assertEquals(22, count("""
            SELECT COUNT(*) FROM user_nutrition_target t JOIN users u ON u.user_id = t.user_id
            WHERE u.email LIKE '%@demo.calojoy.test'
            """));
        assertEquals(19, count("""
            SELECT COUNT(*) FROM users u JOIN user_nutrition_target t
              ON t.user_id = u.user_id AND t.calculated_at = u.latest_nutrition_at
            WHERE u.email LIKE '%@demo.calojoy.test'
            """));

        assertTrue(count("SELECT COUNT(*) FROM food_log") > 0);
        assertTrue(count("SELECT COUNT(*) FROM activity_log") > 0);
        assertEquals(0, count("""
            SELECT COUNT(*) FROM food_log f JOIN users u ON u.user_id = f.user_id
            WHERE u.email LIKE '%@demo.calojoy.test' AND NOT EXISTS
              (SELECT 1 FROM food_log_item i WHERE i.food_log_id = f.food_log_id)
            """));
        for (String table : List.of("food_log", "activity_log")) {
            assertEquals(0, count("SELECT COUNT(*) FROM " + table
                + " l JOIN users u ON u.user_id = l.user_id WHERE u.email LIKE '%@demo.calojoy.test'"
                + " AND (l.event_at >= ? OR l.created_at <> l.event_at OR l.updated_at <> l.event_at)", now));
        }
        assertTrue(count("SELECT COUNT(*) FROM food_log_item WHERE nutrition_source = 'DB' AND food_id IS NOT NULL") > 0);
        assertTrue(count("SELECT COUNT(*) FROM food_log_item WHERE nutrition_source = 'MANUAL' AND food_id IS NULL") > 0);
        Map<String, Object> boba = jdbc.queryForList("""
            SELECT weight_g, calories, protein_g, carbs_g, fat_g FROM food_log_item
            WHERE food_name = 'Bubble milk tea' ORDER BY food_log_item_id FETCH FIRST 1 ROW ONLY
            """).get(0);
        double grams = ((Number) boba.get("weight_g")).doubleValue();
        assertEquals(Math.round(70 * grams / 100 * 10) / 10.0, ((Number) boba.get("calories")).doubleValue());
        assertEquals(Math.round(12.5 * grams / 100 * 10) / 10.0, ((Number) boba.get("carbs_g")).doubleValue());
        assertTrue(count("""
            SELECT COUNT(*) FROM activity_log a JOIN activity_reference r ON r.activity_id = a.activity_id
            JOIN users u ON u.user_id = a.user_id WHERE u.username = 'jeannie'
              AND r.activity_name = 'pickleball' AND a.detail1_value = 90 AND a.detail2_value = 4
              AND a.notes = 'Monday pickleball'
            """) > 0);

        assertStreaksAndXp(now.toLocalDate());
        assertDemoReady(now.toLocalDate());
        assertEquals(Map.of("ACCEPTED", 14L, "PENDING", 4L, "REJECTED", 1L),
            groupedCounts("SELECT status, COUNT(*) FROM friendships f JOIN users u ON u.user_id = f.requester_id"
                + " WHERE u.email LIKE '%@demo.calojoy.test' GROUP BY status"));
        assertEquals("ACCEPTED", friendshipStatus("jeannie", "kelvin"));
        assertEquals("PENDING", friendshipStatus("mrbeast", "jeannie"));
        assertEquals("REJECTED", friendshipStatus("lebron", "jordan"));
        assertEquals(now.toLocalDate().minusDays(40).atTime(20, 0), jdbc.queryForObject(
            "SELECT created_at FROM friendships WHERE requester_id = ? AND receiver_id = ?",
            LocalDateTime.class, userId("jeannie"), userId("kelvin")));
        assertEquals(0, count("""
            SELECT COUNT(*) FROM friendships f JOIN users u ON u.user_id = f.requester_id
            WHERE u.email LIKE '%@demo.calojoy.test' AND
              ((status = 'PENDING' AND status_update_at IS NOT NULL)
                OR (status <> 'PENDING' AND status_update_at <> DATEADD('HOUR', 3, f.created_at)))
            """));
        assertEquals(19, count("""
            SELECT COUNT(*) FROM current_group g JOIN users u ON u.user_id = g.user_id
            WHERE u.email LIKE '%@demo.calojoy.test' AND g.week_start_at = ?
            """, now.toLocalDate().with(java.time.DayOfWeek.MONDAY).atStartOfDay()));
        assertEquals(0, count("SELECT COUNT(*) FROM (SELECT group_id FROM current_group GROUP BY group_id HAVING COUNT(*) > 5) oversized"));
    }

    // The live demo: team accounts start today empty, and Jeannie's next log finishes
    // her 10-day challenge and levels her up.
    private void assertDemoReady(LocalDate today) {
        for (String key : List.of("jeannie", "kelvin", "harish", "winston")) {
            assertEquals(0, logsOn(userId(key), today), key + " has logs today");
        }
        long jeannie = userId("jeannie");
        double lifetime = jdbc.queryForObject(
            "SELECT SUM(points) FROM xp_transaction WHERE user_id = ?", Double.class, jeannie);
        assertEquals(20.0, 250 - lifetime % 250, 0.1);
        Map<String, Object> ongoing = jdbc.queryForMap(
            "SELECT * FROM streak_challenge WHERE user_id = ? AND status = 'ONGOING'", jeannie);
        assertEquals(10L, ((Number) ongoing.get("app_streak_target")).longValue());
        assertEquals(today.minusDays(9), ((java.sql.Date) ongoing.get("started_at")).toLocalDate());
        assertEquals(today.minusDays(1), ((java.sql.Date) ongoing.get("app_last_active_date")).toLocalDate());
        // every cast avatar is one the avatar API would accept; the team keeps the default face
        List<String> avatars = jdbc.queryForList(
            "SELECT avatar FROM users WHERE email LIKE '%@demo.calojoy.test' AND avatar IS NOT NULL", String.class);
        assertEquals(15, avatars.size());
        assertTrue(avatars.stream().allMatch(a -> a.matches(
            "^(calm|curious|surprised|focused|excited|proud|tired|anxious|sad|sleepy|x[0-9a-z]{8})"
                + ":(yellow|coral|pink|mint|blue|purple|rainbow|#[0-9a-fA-F]{6})"
                + ":-?[01](\\.\\d{1,2})?,-?[01](\\.\\d{1,2})?$")), avatars.toString());
        assertEquals(null, jdbc.queryForObject("SELECT avatar FROM users WHERE user_id = ?", String.class, jeannie));
        // the top-up rides stay out of this week's league
        assertEquals(0, count("""
            SELECT COUNT(*) FROM activity_log a JOIN activity_reference r ON r.activity_id = a.activity_id
            WHERE a.user_id = ? AND r.activity_name = 'cycling' AND a.event_at >= ?
            """, jeannie, today.minusDays(7).atStartOfDay()));
    }

    private void assertStreaksAndXp(LocalDate today) {
        assertEquals(Map.of("COMPLETED", 8L, "ONGOING", 6L, "FAILED", 3L), groupedCounts("""
            SELECT s.status, COUNT(*) FROM streak_challenge s JOIN users u ON u.user_id = s.user_id
            WHERE u.email LIKE '%@demo.calojoy.test' GROUP BY s.status
            """));
        assertEquals(8, count("SELECT COUNT(*) FROM xp_transaction WHERE source_type = 'STREAK_CHALLENGE_BONUS'"));
        assertEquals(365.0, jdbc.queryForObject("""
            SELECT SUM(points) FROM xp_transaction WHERE source_type = 'STREAK_CHALLENGE_BONUS'
            """, Double.class));
        assertEquals(0, count("""
            SELECT COUNT(*) FROM streak_challenge s JOIN users u ON u.user_id = s.user_id
            WHERE u.email LIKE '%@demo.calojoy.test' AND s.status = 'COMPLETED' AND NOT EXISTS
              (SELECT 1 FROM xp_transaction x WHERE x.user_id = s.user_id AND x.event_date = s.completed_at
                AND x.source_type = 'STREAK_CHALLENGE_BONUS' AND x.food_log_id IS NULL
                AND x.activity_log_id IS NULL AND x.points = CASE s.app_streak_target
                  WHEN 10 THEN 15 WHEN 25 THEN 40 WHEN 50 THEN 100 END)
            """));
        List<Map<String, Object>> challenges = jdbc.queryForList("""
            SELECT s.* FROM streak_challenge s JOIN users u ON u.user_id = s.user_id
            WHERE u.email LIKE '%@demo.calojoy.test'
            """);
        for (Map<String, Object> challenge : challenges) {
            long owner = ((Number) challenge.get("user_id")).longValue();
            LocalDate start = ((java.sql.Date) challenge.get("started_at")).toLocalDate();
            LocalDate last = ((java.sql.Date) challenge.get("app_last_active_date")).toLocalDate();
            String status = (String) challenge.get("status");
            if (status.equals("COMPLETED")) {
                assertEquals(start.plusDays(((Number) challenge.get("app_streak_target")).longValue() - 1), last);
                assertEquals(last, ((java.sql.Date) challenge.get("completed_at")).toLocalDate());
            } else {
                assertNull(challenge.get("completed_at"));
            }
            LocalDate requiredEnd = status.equals("ONGOING") ? today.minusDays(1) : last;
            start.datesUntil(requiredEnd.plusDays(1)).forEach(day ->
                assertTrue(logsOn(owner, day) > 0, "Missing required streak day: " + owner + " / " + day));
            if (status.equals("FAILED")) {
                assertEquals(0, logsOn(owner, last.plusDays(1)), "A failed streak must retain its missed day");
            } else if (status.equals("ONGOING")) {
                assertEquals(logsOn(owner, today) > 0 ? today : today.minusDays(1), last);
            }
        }
        assertTrue(count("SELECT COUNT(*) FROM xp_transaction WHERE source_type = 'NUTRITION_BONUS'") > 0);
        assertTrue(count("SELECT COUNT(*) FROM xp_transaction WHERE source_type = 'ACTIVITY'") > 0);
        assertEquals(0, count("SELECT COUNT(*) FROM xp_transaction WHERE food_log_id IS NOT NULL AND activity_log_id IS NOT NULL"));
        assertEquals(0, count("""
            SELECT COUNT(*) FROM xp_transaction x JOIN activity_log a ON a.activity_log_id = x.activity_log_id
            WHERE x.created_at <> a.event_at OR x.event_date <> CAST(a.event_at AS DATE)
            """));
        assertEquals(0, count("""
            SELECT COUNT(*) FROM xp_transaction WHERE source_type = 'NUTRITION_BONUS'
              AND (food_log_id IS NOT NULL OR activity_log_id IS NOT NULL OR points < 0 OR points > 11)
            """));
        assertEquals(0, count("""
            SELECT COUNT(*) FROM xp_transaction x WHERE x.source_type = 'NUTRITION_BONUS'
              AND x.created_at <> (SELECT MAX(f.event_at) FROM food_log f
                WHERE f.user_id = x.user_id AND CAST(f.event_at AS DATE) = x.event_date)
            """));
        assertEquals(0, count("""
            SELECT COUNT(*) FROM (SELECT user_id, event_date FROM xp_transaction
              WHERE source_type IN ('ACTIVITY', 'ACTIVITY_EDIT') GROUP BY user_id, event_date
              HAVING SUM(points) > 60.000001) over_cap
            """));
    }

    private long logsOn(long owner, LocalDate day) {
        return count("SELECT COUNT(*) FROM food_log WHERE user_id = ? AND CAST(event_at AS DATE) = ?", owner, day)
            + count("SELECT COUNT(*) FROM activity_log WHERE user_id = ? AND CAST(event_at AS DATE) = ?", owner, day);
    }

    private void regularDependencies(long owner, long other, long demo) {
        LocalDateTime event = NOON.minusDays(2);
        jdbc.update("INSERT INTO food_log (user_id, event_at, created_at, updated_at) VALUES (?, ?, ?, ?)", owner, event, event, event);
        long food = jdbc.queryForObject("SELECT food_log_id FROM food_log WHERE user_id = ?", Long.class, owner);
        jdbc.update("""
            INSERT INTO food_log_item (food_log_id, food_name, weight_g, calories, protein_g, carbs_g, fat_g, nutrition_source)
            VALUES (?, 'Ordinary meal', 100, 200, 10, 20, 5, 'MANUAL')
            """, food);
        long walking = jdbc.queryForObject("SELECT activity_id FROM activity_reference WHERE activity_name = 'walking'", Long.class);
        jdbc.update("""
            INSERT INTO activity_log (user_id, activity_id, detail1_value, event_at, created_at, updated_at)
            VALUES (?, ?, 3, ?, ?, ?)
            """, owner, walking, event, event, event);
        long activity = jdbc.queryForObject("SELECT activity_log_id FROM activity_log WHERE user_id = ?", Long.class, owner);
        jdbc.update("""
            INSERT INTO xp_transaction (user_id, source_type, activity_log_id, points, event_date, created_at)
            VALUES (?, 'ACTIVITY', ?, 6, ?, ?)
            """, owner, activity, event.toLocalDate(), event);
        jdbc.update("""
            INSERT INTO streak_challenge (user_id, started_at, app_last_active_date, app_streak_target, status)
            VALUES (?, ?, ?, 10, 'ONGOING')
            """, owner, TODAY.minusDays(2), TODAY.minusDays(1));
        jdbc.update("INSERT INTO friendships (requester_id, receiver_id, status, created_at) VALUES (?, ?, 'ACCEPTED', ?)", owner, other, event);
        jdbc.update("INSERT INTO friendships (requester_id, receiver_id, status, created_at) VALUES (?, ?, 'PENDING', ?)", demo, owner, event);
        jdbc.update("INSERT INTO quest (action, points, created_at, expires_at) VALUES ('OPEN_APP', 5, ?, ?)", NOON.minusHours(1), NOON.plusHours(1));
        long quest = jdbc.queryForObject("SELECT quest_id FROM quest", Long.class);
        jdbc.update("INSERT INTO quest_target (quest_id, user_id) VALUES (?, ?)", quest, demo);
        jdbc.update("INSERT INTO quest_target (quest_id, user_id) VALUES (?, ?)", quest, owner);
    }

    private User regularUser(String key, boolean profile) {
        User user = userService.createUser(new UserRegistrationRequest(key + "@example.com", "password123"));
        return profile ? userService.saveProfile(user.getId(), new ProfileRequest(
            "Ordinary member", key, null, Gender.MALE, LocalDate.of(1990, 1, 1),
            180.0, 80.0, 1L, NutritionGoal.NUTRITION_BALANCE)) : user;
    }

    private Map<String, List<Map<String, Object>>> regularState(long owner, long other) {
        Map<String, List<Map<String, Object>>> state = new LinkedHashMap<>();
        state.put("users", jdbc.queryForList("SELECT * FROM users WHERE user_id IN (?, ?) ORDER BY user_id", owner, other));
        for (String table : List.of("user_nutrition_target", "food_log", "activity_log", "xp_transaction", "streak_challenge", "quest_target")) {
            state.put(table, jdbc.queryForList("SELECT * FROM " + table + " WHERE user_id = ? ORDER BY 1, 2", owner));
        }
        state.put("items", jdbc.queryForList("""
            SELECT i.* FROM food_log_item i JOIN food_log f ON f.food_log_id = i.food_log_id
            WHERE f.user_id = ? ORDER BY i.food_log_item_id
            """, owner));
        state.put("friendships", jdbc.queryForList("SELECT * FROM friendships WHERE requester_id = ? AND receiver_id = ?", owner, other));
        state.put("quest", jdbc.queryForList("SELECT * FROM quest"));
        return state;
    }

    // NF03: refresh deletes and reseeds in one transaction. Failing at the very last
    // step (after every delete and insert ran) must leave the old demo data intact.
    @Test
    void refreshThatFailsMidSeedRollsBackAndKeepsTheOldDemoData() {
        referenceFixtures();
        User regular = regularUser("regular", true);
        run("seed", NOON.minusDays(1));
        long jeannie = userId("jeannie");
        long withDemo = invitation(regular.getId(), jeannie, null, null);
        Map<String, List<Map<String, Object>>> before = databaseState();
        CompetitionService failing = mock(CompetitionService.class);
        doThrow(new IllegalStateException("regroup failed")).when(failing).regroupNow();

        assertThrows(IllegalStateException.class, () -> run("refresh", NOON, failing));

        assertEquals(before, databaseState());
        assertEquals(jeannie, userId("jeannie"));
        assertEquals(List.of(withDemo), jdbc.queryForList("SELECT invitation_id FROM invitations", Long.class));
        assertDemoHistory(NOON.minusDays(1));
    }

    private void run(String mode, LocalDateTime now) {
        run(mode, now, competitionService);
    }

    private void run(String mode, LocalDateTime now, CompetitionService competitionService) {
        AtomicLong ticks = new AtomicLong();
        try (MockedStatic<LocalDateTime> times = mockStatic(LocalDateTime.class, CALLS_REAL_METHODS);
             MockedStatic<LocalDate> dates = mockStatic(LocalDate.class, CALLS_REAL_METHODS)) {
            // Distinct profile saves need distinct composite target keys, even with a fixed day.
            times.when(LocalDateTime::now).thenAnswer(call -> now.plusNanos(ticks.getAndIncrement() * 1_000_000));
            dates.when(LocalDate::now).thenReturn(now.toLocalDate());
            dates.when(() -> LocalDate.now(ZoneId.of("Australia/Sydney"))).thenReturn(now.toLocalDate());
            new DemoDataSeeder(mode, userService, users, locations, foods, activities, foodLogs,
                activityLogs, nutritionTargets, streaks, friendships, xpService, competitionService,
                jdbc, new TransactionTemplate(transactionManager), entityManager).run(new DefaultApplicationArguments());
        }
    }

    private void referenceFixtures() {
        new ResourceDatabasePopulator(new ClassPathResource("sql/LOCATION.sql"),
            new ClassPathResource("sql/FOOD_REFERENCE.sql"),
            new ClassPathResource("sql/ACTIVITY_REFERENCE.sql")).execute(dataSource);
    }

    private void assertDedicatedDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            assertEquals(DATABASE, connection.getMetaData().getURL());
            assertEquals("H2", connection.getMetaData().getDatabaseProductName());
        }
    }

    private void cleanDatabase() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            CHILD_TABLES.forEach(table -> jdbc.update("DELETE FROM " + table));
            jdbc.update("UPDATE users SET latest_nutrition_at = NULL");
            jdbc.update("DELETE FROM user_nutrition_target");
            jdbc.update("DELETE FROM users");
            for (String table : List.of("food_reference", "activity_reference", "location")) {
                jdbc.update("DELETE FROM " + table);
            }
        });
    }

    private Map<String, List<Map<String, Object>>> databaseState() {
        List<String> tables = new ArrayList<>(CHILD_TABLES);
        tables.addAll(List.of("users", "user_nutrition_target", "food_reference", "activity_reference", "location"));
        Map<String, List<Map<String, Object>>> state = new LinkedHashMap<>();
        tables.forEach(table -> state.put(table, jdbc.queryForList("SELECT * FROM " + table + " ORDER BY 1, 2")));
        return state;
    }

    private List<Long> demoIds() {
        return jdbc.queryForList("SELECT user_id FROM users WHERE email LIKE '%@demo.calojoy.test' ORDER BY user_id", Long.class);
    }

    private long userId(String username) {
        return jdbc.queryForObject("SELECT user_id FROM users WHERE username = ?", Long.class, username);
    }

    private String friendshipStatus(String requester, String receiver) {
        return jdbc.queryForObject("SELECT status FROM friendships WHERE requester_id = ? AND receiver_id = ?",
            String.class, userId(requester), userId(receiver));
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private Map<String, Long> groupedCounts(String sql) {
        Map<String, Long> result = new LinkedHashMap<>();
        jdbc.query(sql, (org.springframework.jdbc.core.RowCallbackHandler) row -> result.put(row.getString(1), row.getLong(2)));
        return result;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {
        @Bean
        PasswordEncoder passwordEncoder() {
            return PasswordEncoderFactories.createDelegatingPasswordEncoder();
        }
    }
}
