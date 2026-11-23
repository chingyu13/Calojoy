package com.caljoy.unit.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.caljoy.model.*;
import com.caljoy.model.enums.StreakChallengeStatus;
import com.caljoy.repository.StreakChallengeRepository;
import com.caljoy.service.*;

/**
 * Requirements: docs/business_logic/6_Active_Day__Streak.md defines accepted targets,
 * terminal states and completion rewards. Expiry cutoffs and replacing an ongoing
 * challenge below characterize the service; they are not confirmed product rules.
 * docs/ui/business-logic-ux.md explicitly labels the grace period and single ongoing
 * challenge as assumptions. These tests do not approve the known backdated-event gap.
 */
@ExtendWith(MockitoExtension.class)
class StreakChallengeServiceTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 31);
    @Mock StreakChallengeRepository repository;
    @Mock UserService users;
    @Mock XpService xp;
    @InjectMocks StreakChallengeService service;

    @ParameterizedTest @ValueSource(longs = {10, 25, 50})
    void acceptingSupportedTargetInitializesChallenge(long days) {
        User owner = user();
        when(users.requireUserForUpdate(42L)).thenReturn(owner);
        when(repository.findFirstByUser_IdAndStatusOrderByStartedAtDesc(42L, StreakChallengeStatus.ONGOING)).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        StreakChallenge created;
        try (MockedStatic<LocalDate> dates = fixed(TODAY)) { created = service.newStreak(42L, days); }
        assertSame(owner, created.getUser()); assertEquals(TODAY, created.getStartedAt());
        assertEquals(days, created.getAppStreakTarget()); assertEquals(StreakChallengeStatus.ONGOING, created.getStatus());
        assertNull(created.getAppLastActiveDate()); assertNull(created.getCompletedAt());
        verify(repository).save(created); verifyNoInteractions(xp);
    }
    @Test void acceptingWhileAChallengeIsStillAliveIsConflictAndLeavesItOngoing() {
        StreakChallenge old = challenge(TODAY.minusDays(2), TODAY.minusDays(1), StreakChallengeStatus.ONGOING, 10);
        when(users.requireUserForUpdate(42L)).thenReturn(user());
        when(repository.findFirstByUser_IdAndStatusOrderByStartedAtDesc(42L, StreakChallengeStatus.ONGOING)).thenReturn(Optional.of(old));
        ResponseStatusException conflict;
        try (MockedStatic<LocalDate> dates = fixed(TODAY)) { conflict = assertThrows(ResponseStatusException.class, () -> service.newStreak(42L, 25L)); }
        assertEquals(409, conflict.getStatusCode().value());
        assertEquals(StreakChallengeStatus.ONGOING, old.getStatus());
        verify(repository, never()).save(any()); verifyNoInteractions(xp);
    }
    @Test void acceptingAfterTheOngoingStreakBrokeExpiresItAndStartsANewOne() {
        StreakChallenge old = challenge(TODAY.minusDays(5), TODAY.minusDays(2), StreakChallengeStatus.ONGOING, 10);
        when(users.requireUserForUpdate(42L)).thenReturn(user());
        when(repository.findFirstByUser_IdAndStatusOrderByStartedAtDesc(42L, StreakChallengeStatus.ONGOING)).thenReturn(Optional.of(old));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        StreakChallenge created;
        try (MockedStatic<LocalDate> dates = fixed(TODAY)) { created = service.newStreak(42L, 25L); }
        assertEquals(StreakChallengeStatus.FAILED, old.getStatus());
        assertEquals(StreakChallengeStatus.ONGOING, created.getStatus()); assertEquals(25L, created.getAppStreakTarget());
    }
    @ParameterizedTest @NullSource @ValueSource(longs = {0, 11})
    void unsupportedTargetIsBadRequestBeforeUserLookupOrStateMutation(Long days) {
        ResponseStatusException failure = assertThrows(ResponseStatusException.class, () -> service.newStreak(42L, days));
        assertEquals(400, failure.getStatusCode().value());
        assertEquals("No XP reward configured for a " + days + "-day streak challenge.", failure.getReason());
        verifyNoInteractions(repository, users, xp);
    }
    @Test void unavailableUserDoesNotFailOrReplaceAnExistingChallenge() {
        ResponseStatusException missing = new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please sign in again to continue.");
        when(users.requireUserForUpdate(42L)).thenThrow(missing);
        assertSame(missing, assertThrows(ResponseStatusException.class, () -> service.newStreak(42L, 10L)));
        verifyNoInteractions(repository, xp);
    }
    @ParameterizedTest @CsvSource({"0,NONE,true", "-1,NONE,false", "-2,-1,true", "-3,-2,false", "-1,0,true"})
    void characterizesCurrentExpiryAtCalendarDateBoundaries(int startedOffset, String lastOffset, boolean active) {
        StreakChallenge challenge = challenge(TODAY.plusDays(startedOffset),
            lastOffset.equals("NONE") ? null : TODAY.plusDays(Integer.parseInt(lastOffset)), StreakChallengeStatus.ONGOING, 10);
        when(repository.findFirstByUser_IdAndStatusOrderByStartedAtDesc(42L, StreakChallengeStatus.ONGOING)).thenReturn(Optional.of(challenge));
        try (MockedStatic<LocalDate> dates = fixed(TODAY)) {
            if (active) assertSame(challenge, service.getStreakChallenge(42L));
            else assertNull(service.getStreakChallenge(42L));
        }
        assertEquals(active ? StreakChallengeStatus.ONGOING : StreakChallengeStatus.FAILED, challenge.getStatus());
        verify(repository, never()).save(any()); verifyNoInteractions(xp);
    }
    @Test void characterizesHistoryExpiryAndPreservesTerminalChallenges() {
        StreakChallenge active = challenge(TODAY, null, StreakChallengeStatus.ONGOING, 10);
        StreakChallenge expired = challenge(TODAY.minusDays(3), TODAY.minusDays(2), StreakChallengeStatus.ONGOING, 10);
        StreakChallenge neverStarted = challenge(TODAY.minusDays(1), null, StreakChallengeStatus.ONGOING, 10);
        StreakChallenge completed = challenge(TODAY.minusDays(40), TODAY.minusDays(30), StreakChallengeStatus.COMPLETED, 10);
        completed.setCompletedAt(TODAY.minusDays(30));
        StreakChallenge failed = challenge(TODAY.minusDays(50), null, StreakChallengeStatus.FAILED, 10);
        List<StreakChallenge> history = List.of(active, neverStarted, expired, completed, failed);
        when(repository.findByUser_IdOrderByStartedAtDesc(42L)).thenReturn(history);
        try (MockedStatic<LocalDate> dates = fixed(TODAY)) { assertSame(history, service.getStreakChallenges(42L)); }
        assertEquals(StreakChallengeStatus.ONGOING, active.getStatus());
        assertEquals(StreakChallengeStatus.FAILED, expired.getStatus()); assertEquals(StreakChallengeStatus.FAILED, neverStarted.getStatus());
        assertEquals(StreakChallengeStatus.COMPLETED, completed.getStatus()); assertEquals(TODAY.minusDays(30), completed.getCompletedAt());
        assertEquals(StreakChallengeStatus.FAILED, failed.getStatus());
        verifyNoInteractions(xp);
    }
    // Calendar-date fixtures only, including Sydney's DST-change date; no elapsed-time,
    // zone-conversion, concurrent-update or cross-transaction guarantee is established.
    @ParameterizedTest @ValueSource(strings = {"2028-02-29", "2027-01-01", "2026-10-04"})
    void calendarDateCompletionDelegatesRewardOnceForSequentialUpdates(String date) {
        LocalDate today = LocalDate.parse(date);
        StreakChallenge challenge = challenge(today.minusDays(9), today.minusDays(1), StreakChallengeStatus.ONGOING, 10);
        when(repository.findFirstByUser_IdAndStatusOrderByStartedAtDesc(42L, StreakChallengeStatus.ONGOING))
            .thenAnswer(invocation -> challenge.getStatus() == StreakChallengeStatus.ONGOING ? Optional.of(challenge) : Optional.empty());
        try (MockedStatic<LocalDate> dates = fixed(today)) { service.updateStreak(42L); service.updateStreak(42L); }
        assertEquals(today, challenge.getAppLastActiveDate()); assertEquals(today, challenge.getCompletedAt());
        assertEquals(StreakChallengeStatus.COMPLETED, challenge.getStatus());
        verify(xp).updateStreakXp(challenge.getUser(), today, 10L); verifyNoMoreInteractions(xp);
    }
    @Test void sameDayActivityBeforeTargetUpdatesProgressWithoutReward() {
        StreakChallenge challenge = challenge(TODAY.minusDays(1), TODAY.minusDays(1), StreakChallengeStatus.ONGOING, 10);
        when(repository.findFirstByUser_IdAndStatusOrderByStartedAtDesc(42L, StreakChallengeStatus.ONGOING)).thenReturn(Optional.of(challenge));
        try (MockedStatic<LocalDate> dates = fixed(TODAY)) { service.updateStreak(42L); }
        assertEquals(TODAY, challenge.getAppLastActiveDate()); assertNull(challenge.getCompletedAt());
        assertEquals(StreakChallengeStatus.ONGOING, challenge.getStatus()); verifyNoInteractions(xp);
    }
    @Test void noChallengeOrCurrentlyExpiredChallengeProducesNoReward() {
        when(repository.findFirstByUser_IdAndStatusOrderByStartedAtDesc(42L, StreakChallengeStatus.ONGOING)).thenReturn(Optional.empty());
        assertNull(service.getStreakChallenge(42L)); service.updateStreak(42L);
        StreakChallenge expired = challenge(TODAY.minusDays(9), TODAY.minusDays(2), StreakChallengeStatus.ONGOING, 10);
        when(repository.findFirstByUser_IdAndStatusOrderByStartedAtDesc(42L, StreakChallengeStatus.ONGOING)).thenReturn(Optional.of(expired));
        try (MockedStatic<LocalDate> dates = fixed(TODAY)) { service.updateStreak(42L); }
        assertEquals(StreakChallengeStatus.FAILED, expired.getStatus()); assertEquals(TODAY.minusDays(2), expired.getAppLastActiveDate());
        assertNull(expired.getCompletedAt()); verifyNoInteractions(xp);
    }
    private static User user() { User user = new User(); user.setId(42L); return user; }
    private static StreakChallenge challenge(LocalDate started, LocalDate last, StreakChallengeStatus status, long target) {
        StreakChallenge challenge = new StreakChallenge(); challenge.setUser(user()); challenge.setStartedAt(started);
        challenge.setAppLastActiveDate(last); challenge.setStatus(status); challenge.setAppStreakTarget(target); return challenge;
    }
    private static MockedStatic<LocalDate> fixed(LocalDate today) {
        MockedStatic<LocalDate> dates = mockStatic(LocalDate.class, CALLS_REAL_METHODS);
        dates.when(LocalDate::now).thenReturn(today); return dates;
    }
}
