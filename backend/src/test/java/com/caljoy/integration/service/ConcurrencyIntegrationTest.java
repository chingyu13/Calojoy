package com.caljoy.integration.service;

import static org.junit.jupiter.api.Assertions.*;

import java.sql.Connection;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.dto.InvitationCreateRequest;
import com.caljoy.dto.InvitationReplyRequest;
import com.caljoy.dto.QuestRequest;
import com.caljoy.model.Friendship;
import com.caljoy.model.User;
import com.caljoy.model.enums.FriendshipStatus;
import com.caljoy.model.enums.InvitationStatus;
import com.caljoy.model.enums.InvitationType;
import com.caljoy.model.enums.QuestAction;
import com.caljoy.repository.FriendshipRepository;
import com.caljoy.repository.UserRepository;
import com.caljoy.service.InvitationService;
import com.caljoy.service.QuestService;
import com.caljoy.service.StreakChallengeService;
import com.caljoy.service.UserService;
import com.caljoy.service.XpService;

/**
 * NF03: actions that must happen once are raced from two threads released by the
 * same latch. Each service call runs in its own committed transaction (no outer
 * test transaction), so the row locks are real and exactly one call may win.
 * Several rounds per case make an unlucky non-overlapping schedule unlikely.
 */
@DataJpaTest(showSql = false)
@Import({QuestService.class, StreakChallengeService.class, UserService.class, XpService.class,
    InvitationService.class, ConcurrencyIntegrationTest.TestConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ConcurrencyIntegrationTest {

    private static final String DATABASE = "jdbc:h2:mem:concurrency_integration";
    private static final int ROUNDS = 5;
    private static final List<String> TABLES = List.of(
        "invitation_photos", "invitations", "xp_transaction", "streak_challenge", "friendships",
        "quest_target", "quest", "users");

    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbc;
    @Autowired QuestService quests;
    @Autowired StreakChallengeService streaks;
    @Autowired InvitationService invitations;
    @Autowired UserRepository users;
    @Autowired FriendshipRepository friendships;

    @DynamicPropertySource
    static void isolatedDatabase(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url",
            () -> DATABASE + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE");
        properties.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
    }

    @BeforeEach
    @AfterEach
    void cleanDedicatedDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            assertEquals(DATABASE, connection.getMetaData().getURL());
        }
        TABLES.forEach(table -> jdbc.update("DELETE FROM " + table));
    }

    @Test
    void twoSimultaneousQuestClaimsPayOnce() throws Exception {
        User member = user("race-quest", "Racer");
        for (int round = 0; round < ROUNDS; round++) {
            Long questId = quests.send(new QuestRequest(QuestAction.OPEN_APP, 5.0, 30,
                "SELECT user_id FROM users WHERE username = 'race-quest'")).id();

            assertOneWinsOneConflicts(race(
                () -> quests.claim(member.getId(), questId),
                () -> quests.claim(member.getId(), questId)));

            assertEquals(1, count("SELECT COUNT(*) FROM quest_target WHERE quest_id = ? AND completed_at IS NOT NULL", questId));
        }
        assertEquals(ROUNDS, count("SELECT COUNT(*) FROM xp_transaction WHERE user_id = ? AND source_type = 'SUGGESTION_BONUS'",
            member.getId()));
    }

    @Test
    void twoSimultaneousStreakAcceptsStartOneChallenge() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            User member = user("race-streak-" + round, "Streaker");

            assertOneWinsOneConflicts(race(
                () -> streaks.newStreak(member.getId(), 10L),
                () -> streaks.newStreak(member.getId(), 25L)));

            assertEquals(1, count("SELECT COUNT(*) FROM streak_challenge WHERE user_id = ? AND status = 'ONGOING'",
                member.getId()));
        }
    }

    @Test
    void twoSimultaneousRepliesAnswerTheInvitationOnce() throws Exception {
        User requester = user("race-inviter", "Inviter");
        User receiver = user("race-invitee", "Invitee");
        friends(requester, receiver);
        for (int round = 0; round < ROUNDS; round++) {
            Long id = invite(requester, receiver);

            List<Object> results = race(
                () -> invitations.replyToInvitation(receiver.getId(), id,
                    new InvitationReplyRequest(InvitationStatus.ACCEPTED, "yes")),
                () -> invitations.replyToInvitation(receiver.getId(), id,
                    new InvitationReplyRequest(InvitationStatus.REJECTED, "no")));
            assertOneWinsOneConflicts(results);

            // The stored answer is the winner's, not a mix of both requests
            String winner = results.get(0) instanceof Exception ? "REJECTED" : "ACCEPTED";
            assertEquals(winner, jdbc.queryForObject(
                "SELECT status FROM invitations WHERE invitation_id = ?", String.class, id));
        }
    }

    @Test
    void bothPeopleCompletingAtOnceCompletesTheInvitationOnce() throws Exception {
        User requester = user("race-host", "Host");
        User receiver = user("race-guest", "Guest");
        friends(requester, receiver);
        for (int round = 0; round < ROUNDS; round++) {
            Long id = invite(requester, receiver);
            invitations.replyToInvitation(receiver.getId(), id, new InvitationReplyRequest(InvitationStatus.ACCEPTED, null));
            byte[] photo = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1};

            List<Object> results = race(
                () -> invitations.completeInvitation(requester.getId(), id, "done", null, photo, "image/jpeg"),
                () -> invitations.completeInvitation(receiver.getId(), id, "done too", null, photo, "image/jpeg"));
            assertOneWinsOneConflicts(results);

            Long completedBy = jdbc.queryForObject(
                "SELECT completed_by FROM invitations WHERE invitation_id = ?", Long.class, id);
            assertEquals(results.get(0) instanceof Exception ? receiver.getId() : requester.getId(), completedBy);
            assertEquals(1, count("SELECT COUNT(*) FROM invitation_photos WHERE invitation_id = ?", id));
        }
    }

    // Runs both calls at the same moment; each result is the return value or the exception.
    private static List<Object> race(Callable<?> first, Callable<?> second) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<?> call : List.of(first, second)) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    try {
                        return call.call();
                    } catch (Exception e) {
                        return e;
                    }
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            go.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<Object> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    // The loser sees the winner's committed row (409), or the database gave up
    // waiting for the lock (ConcurrencyFailureException, answered 409 by the API).
    private static void assertOneWinsOneConflicts(List<Object> results) {
        List<Object> failures = results.stream().filter(Exception.class::isInstance).toList();
        assertEquals(1, failures.size(), "exactly one call must fail: " + results);
        Object failure = failures.get(0);
        if (failure instanceof ResponseStatusException conflict) {
            assertEquals(409, conflict.getStatusCode().value(), conflict.getReason());
        } else {
            assertInstanceOf(ConcurrencyFailureException.class, failure);
        }
    }

    private Long invite(User requester, User receiver) {
        LocalDate today = LocalDate.now(ZoneId.of("Australia/Sydney"));
        return invitations.createInvitation(requester.getId(),
            new InvitationCreateRequest(receiver.getId(), InvitationType.FOOD, "noodles", today, null)).id();
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private User user(String username, String name) {
        User user = new User();
        user.setUsername(username);
        user.setEmail(username + "@example.com");
        user.setPassword("encoded");
        user.setName(name);
        return users.saveAndFlush(user);
    }

    private void friends(User a, User b) {
        Friendship friendship = new Friendship();
        friendship.setRequester(a);
        friendship.setReceiver(b);
        friendship.setStatus(FriendshipStatus.ACCEPTED);
        friendships.saveAndFlush(friendship);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {
        @Bean
        PasswordEncoder passwordEncoder() {
            return PasswordEncoderFactories.createDelegatingPasswordEncoder();
        }
    }
}
