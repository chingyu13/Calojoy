package com.caljoy.integration.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import jakarta.persistence.EntityManager;
import com.caljoy.model.*;
import com.caljoy.model.enums.*;
import com.caljoy.repository.*;
import com.caljoy.service.*;

/**
 * Reward amount, null log references and terminal states follow
 * docs/business_logic/6_Active_Day__Streak.md. Expiry and replacement assertions
 * characterize current behavior; the UI document labels related policies as assumptions.
 * DataJpaTest rolls back each test: flush/clear reloads data within the same transaction,
 * so repeated-update assertions do not prove concurrent or cross-transaction idempotence.
 */
@DataJpaTest
@Import({StreakChallengeService.class, UserService.class, XpService.class, StreakChallengeIntegrationTest.TestConfig.class})
class StreakChallengeIntegrationTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 31);
    @Autowired StreakChallengeService service;
    @Autowired XpService xp;
    @Autowired StreakChallengeRepository challenges;
    @Autowired UserRepository users;
    @Autowired XpTransactionRepository transactions;
    @Autowired EntityManager entityManager;
    private User owner;
    @BeforeEach void fixture() { owner = user("streak-integration"); }

    @ParameterizedTest @CsvSource({"10,15", "25,40", "50,100"})
    void sequentialUpdatesInOneTransactionPersistOneRewardWithNullLogReferences(long days, double points) {
        StreakChallenge challenge = save(owner, TODAY.minusDays(days - 1), TODAY.minusDays(1), StreakChallengeStatus.ONGOING, days);
        try (MockedStatic<LocalDate> dates = fixed()) {
            service.updateStreak(owner.getId()); entityManager.flush(); entityManager.clear();
            service.updateStreak(owner.getId()); entityManager.flush(); entityManager.clear();
        }
        StreakChallenge persisted = challenges.findById(challenge.getId()).orElseThrow();
        assertEquals(StreakChallengeStatus.COMPLETED, persisted.getStatus());
        assertEquals(TODAY, persisted.getCompletedAt()); assertEquals(TODAY, persisted.getAppLastActiveDate());
        List<XpTransaction> ledger = transactions.findByUserIdOrderByCreatedAtDesc(owner.getId());
        assertEquals(1, ledger.size());
        XpTransaction reward = ledger.get(0);
        assertEquals(owner.getId(), reward.getUser().getId()); assertEquals(XpSourceType.STREAK_CHALLENGE_BONUS, reward.getSourceType());
        assertEquals(points, reward.getPoints()); assertEquals(TODAY, reward.getEventDate());
        assertNull(reward.getActivityLog()); assertNull(reward.getFoodLog()); assertNotNull(reward.getCreatedAt());
    }
    @Test void acceptanceIsRefusedWhileTheOngoingChallengeIsAlive() {
        StreakChallenge old = save(owner, TODAY.minusDays(3), TODAY.minusDays(1), StreakChallengeStatus.ONGOING, 10);
        ResponseStatusException conflict;
        try (MockedStatic<LocalDate> dates = fixed()) { conflict = assertThrows(ResponseStatusException.class, () -> service.newStreak(owner.getId(), 25L)); entityManager.flush(); entityManager.clear(); }
        assertEquals(409, conflict.getStatusCode().value());
        assertEquals(StreakChallengeStatus.ONGOING, challenges.findById(old.getId()).orElseThrow().getStatus());
        assertEquals(1, challenges.findByUser_IdOrderByStartedAtDesc(owner.getId()).size());
    }
    @Test void acceptancePersistsNewChallengeOnceTheOldStreakHasBroken() {
        StreakChallenge old = save(owner, TODAY.minusDays(5), TODAY.minusDays(2), StreakChallengeStatus.ONGOING, 10);
        StreakChallenge created;
        try (MockedStatic<LocalDate> dates = fixed()) { created = service.newStreak(owner.getId(), 25L); entityManager.flush(); entityManager.clear(); }
        assertEquals(StreakChallengeStatus.FAILED, challenges.findById(old.getId()).orElseThrow().getStatus());
        StreakChallenge fresh = challenges.findById(created.getId()).orElseThrow();
        assertEquals(TODAY, fresh.getStartedAt()); assertEquals(25L, fresh.getAppStreakTarget());
        assertEquals(StreakChallengeStatus.ONGOING, fresh.getStatus()); assertNull(fresh.getCompletedAt()); assertNull(fresh.getAppLastActiveDate());
        assertTrue(transactions.findByUserIdOrderByCreatedAtDesc(owner.getId()).isEmpty());
    }
    @Test void historyIsUserScopedAndCharacterizesCurrentExpiryPersistence() {
        StreakChallenge current = save(owner, TODAY, TODAY, StreakChallengeStatus.ONGOING, 10);
        StreakChallenge expired = save(owner, TODAY.minusDays(20), TODAY.minusDays(2), StreakChallengeStatus.ONGOING, 25);
        StreakChallenge completed = save(owner, TODAY.minusDays(40), TODAY.minusDays(31), StreakChallengeStatus.COMPLETED, 10);
        completed.setCompletedAt(TODAY.minusDays(31));
        save(user("streak-foreign"), TODAY, TODAY, StreakChallengeStatus.ONGOING, 50);
        entityManager.flush(); entityManager.clear();
        try (MockedStatic<LocalDate> dates = fixed()) {
            List<StreakChallenge> history = service.getStreakChallenges(owner.getId());
            assertEquals(List.of(current.getId(), expired.getId(), completed.getId()), history.stream().map(StreakChallenge::getId).toList());
            entityManager.flush(); entityManager.clear();
        }
        assertEquals(StreakChallengeStatus.FAILED, challenges.findById(expired.getId()).orElseThrow().getStatus());
        assertEquals(StreakChallengeStatus.ONGOING, challenges.findById(current.getId()).orElseThrow().getStatus());
        assertEquals(TODAY.minusDays(31), challenges.findById(completed.getId()).orElseThrow().getCompletedAt());
        assertTrue(transactions.findByUserIdOrderByCreatedAtDesc(owner.getId()).isEmpty());
    }
    @Test void unsupportedChallengeAndRewardDoNotMutateExistingChallengeOrCreateLedgerRows() {
        StreakChallenge old = save(owner, TODAY, null, StreakChallengeStatus.ONGOING, 10);
        ResponseStatusException invalid = assertThrows(ResponseStatusException.class, () -> service.newStreak(owner.getId(), 11L));
        assertEquals(400, invalid.getStatusCode().value());
        ResponseStatusException invalidReward = assertThrows(ResponseStatusException.class, () -> xp.updateStreakXp(owner, TODAY, 11L));
        assertEquals(400, invalidReward.getStatusCode().value());
        entityManager.flush(); entityManager.clear();
        assertEquals(StreakChallengeStatus.ONGOING, challenges.findById(old.getId()).orElseThrow().getStatus());
        assertEquals(1, challenges.findByUser_IdOrderByStartedAtDesc(owner.getId()).size());
        assertTrue(transactions.findByUserIdOrderByCreatedAtDesc(owner.getId()).isEmpty());
    }
    private User user(String name) { User user = new User(); user.setEmail(name + "@example.com"); user.setPassword("encoded"); return users.saveAndFlush(user); }
    private StreakChallenge save(User user, LocalDate started, LocalDate last, StreakChallengeStatus status, long target) {
        StreakChallenge challenge = new StreakChallenge(); challenge.setUser(user); challenge.setStartedAt(started);
        challenge.setAppLastActiveDate(last); challenge.setStatus(status); challenge.setAppStreakTarget(target); return challenges.saveAndFlush(challenge);
    }
    private static MockedStatic<LocalDate> fixed() {
        MockedStatic<LocalDate> dates = mockStatic(LocalDate.class, CALLS_REAL_METHODS); dates.when(LocalDate::now).thenReturn(TODAY); return dates;
    }
    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {
        @Bean PasswordEncoder passwordEncoder() { return PasswordEncoderFactories.createDelegatingPasswordEncoder(); }
    }
}
