package com.caljoy.unit.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.time.*;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import com.caljoy.competition.CompetitionGroupMatcher;
import com.caljoy.model.*;
import com.caljoy.model.enums.FriendshipStatus;
import com.caljoy.repository.*;
import com.caljoy.service.*;

@ExtendWith(MockitoExtension.class)
class CompetitionGenerationTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 10, 5);
    private static final LocalDateTime WEEK = MONDAY.atStartOfDay();
    @Mock CurrentGroupRepository groups;
    @Mock XpTransactionRepository transactions;
    @Mock UserRepository users;
    @Mock FriendshipRepository friendships;
    @Mock CompetitionGroupMatcher matcher;
    @Mock XpService xp;
    @InjectMocks CompetitionService service;

    @Test void emptyUserPoolHasNoAssignmentOrPersistenceSideEffects() {
        when(users.findByNameIsNotNull()).thenReturn(List.of());
        service.generateWeeklyGroups();
        verify(users).findByNameIsNotNull();
        verifyNoMoreInteractions(users);
        verifyNoInteractions(groups, friendships, matcher, transactions, xp);
    }
    @Test void firstGenerationAssignsAllUsersAndUsesSydneyMondayEvenOnSundayOrDstWeek() {
        arrange(List.of(), List.of(List.of(3L, 1L), List.of(2L)));
        try (MockedStatic<LocalDate> dates = mockStatic(LocalDate.class, CALLS_REAL_METHODS)) {
            dates.when(() -> LocalDate.now(ZoneId.of("Australia/Sydney"))).thenReturn(MONDAY.plusDays(6));
            service.generateWeeklyGroups();
        }
        Map<Long, CurrentGroup> saved = saved();
        assertEquals(Set.of(1L, 2L, 3L), saved.keySet());
        assertEquals(1L, saved.get(3L).getGroupId()); assertEquals(1L, saved.get(1L).getGroupId());
        assertEquals(2L, saved.get(2L).getGroupId());
        saved.values().forEach(group -> { assertEquals(WEEK, group.getWeekStartAt()); assertNull(group.getLastGroupId()); });
        ArgumentCaptor<Map<Long, Long>> previous = ArgumentCaptor.forClass(Map.class);
        verify(matcher).matchGroups(eq(List.of(1L, 2L, 3L)), previous.capture(), eq(List.of()));
        assertEquals(Set.of(1L, 2L, 3L), previous.getValue().keySet());
        assertTrue(previous.getValue().values().stream().allMatch(Objects::isNull));
        verify(friendships).findAcceptedBetweenUsers(List.of(1L, 2L, 3L), FriendshipStatus.ACCEPTED);
        verifyNoInteractions(transactions, xp);
    }
    @Test void rolloverRemembersEachUsersPreviousGroup() {
        CurrentGroup lastWeek = group(1L, 99L, 88L, WEEK.minusWeeks(1));
        CurrentGroup older = group(2L, 41L, 7L, WEEK.minusWeeks(3));
        arrange(List.of(lastWeek, older), List.of(List.of(2L, 3L), List.of(1L)));
        try (MockedStatic<LocalDate> dates = fixedToday()) { service.generateWeeklyGroups(); }
        Map<Long, CurrentGroup> saved = saved();
        assertSame(lastWeek, saved.get(1L)); assertEquals(99L, lastWeek.getLastGroupId()); assertEquals(2L, lastWeek.getGroupId());
        assertSame(older, saved.get(2L)); assertEquals(41L, older.getLastGroupId()); assertEquals(1L, older.getGroupId());
        assertNull(saved.get(3L).getLastGroupId());
        saved.values().forEach(group -> assertEquals(WEEK, group.getWeekStartAt()));
        ArgumentCaptor<Map<Long, Long>> previous = ArgumentCaptor.forClass(Map.class);
        verify(matcher).matchGroups(eq(List.of(1L, 2L, 3L)), previous.capture(), eq(List.of()));
        assertEquals(99L, previous.getValue().get(1L)); assertEquals(41L, previous.getValue().get(2L));
        assertNull(previous.getValue().get(3L));
    }
    @Test void secondRunInTheSameWeekChangesNothing() {
        CurrentGroup current = group(1L, 4L, 2L, WEEK);
        when(users.findByNameIsNotNull()).thenReturn(List.of(user(1L), user(2L)));
        when(groups.findAllForUpdate()).thenReturn(List.of(current));
        try (MockedStatic<LocalDate> dates = fixedToday()) { service.generateWeeklyGroups(); }
        assertEquals(4L, current.getGroupId()); assertEquals(2L, current.getLastGroupId());
        verify(groups, never()).saveAll(any());
        verifyNoInteractions(friendships, matcher, transactions, xp);
    }
    @Test void regroupNowRebuildsThisWeekAndKeepsLastWeeksGroup() {
        CurrentGroup current = group(1L, 4L, 2L, WEEK);
        arrange(List.of(current), List.of(List.of(1L, 2L, 3L)));
        try (MockedStatic<LocalDate> dates = fixedToday()) { service.regroupNow(); }
        assertEquals(1L, current.getGroupId()); assertEquals(2L, current.getLastGroupId());
        ArgumentCaptor<Map<Long, Long>> previous = ArgumentCaptor.forClass(Map.class);
        verify(matcher).matchGroups(eq(List.of(1L, 2L, 3L)), previous.capture(), eq(List.of()));
        assertEquals(2L, previous.getValue().get(1L));
    }
    static Stream<Arguments> invalidAssignments() {
        return Stream.of(
            Arguments.of(null, "Assignments cannot be null"),
            Arguments.of(List.of(List.of(1L, 1L, 2L, 3L)), "A user cannot be assigned more than once"),
            Arguments.of(List.of(Arrays.asList(1L, null, 2L, 3L)), "A user cannot be assigned more than once"),
            Arguments.of(List.of(List.of(1L, 2L)), "Every eligible user must be assigned exactly once"),
            Arguments.of(List.of(List.of(1L, 2L, 3L, 99L)), "Every eligible user must be assigned exactly once"),
            Arguments.of(List.of(), "Every eligible user must be assigned exactly once"));
    }
    @ParameterizedTest @MethodSource("invalidAssignments")
    void invalidMatcherOutputDoesNotMutateAssignmentsOrPersist(List<List<Long>> assignments, String reason) {
        CurrentGroup old = group(1L, 99L, 88L, WEEK.minusWeeks(1));
        arrange(List.of(old), assignments);
        try (MockedStatic<LocalDate> dates = fixedToday()) {
            assertEquals(reason, assertThrows(IllegalStateException.class, service::generateWeeklyGroups).getMessage());
        }
        assertEquals(99L, old.getGroupId()); assertEquals(88L, old.getLastGroupId()); assertEquals(WEEK.minusWeeks(1), old.getWeekStartAt());
        verify(groups, never()).saveAll(any());
        verifyNoInteractions(transactions, xp);
    }
    @Test void matcherFailurePropagatesWithoutWrites() {
        when(users.findByNameIsNotNull()).thenReturn(List.of(user(1L)));
        when(groups.findAllForUpdate()).thenReturn(List.of());
        when(friendships.findAcceptedBetweenUsers(anyList(), eq(FriendshipStatus.ACCEPTED))).thenReturn(List.of());
        IllegalStateException broken = new IllegalStateException("matching failed");
        when(matcher.matchGroups(anyList(), anyMap(), anyList())).thenThrow(broken);
        assertSame(broken, assertThrows(IllegalStateException.class, service::generateWeeklyGroups));
        verify(groups, never()).saveAll(any());
    }
    private void arrange(List<CurrentGroup> existing, List<List<Long>> assignments) {
        when(users.findByNameIsNotNull()).thenReturn(List.of(user(1L), user(2L), user(3L)));
        when(groups.findAllForUpdate()).thenReturn(existing);
        when(friendships.findAcceptedBetweenUsers(anyList(), eq(FriendshipStatus.ACCEPTED))).thenReturn(List.of());
        when(matcher.matchGroups(anyList(), anyMap(), anyList())).thenReturn(assignments);
    }
    private Map<Long, CurrentGroup> saved() {
        ArgumentCaptor<Iterable<CurrentGroup>> captured = ArgumentCaptor.forClass(Iterable.class);
        verify(groups).saveAll(captured.capture());
        Map<Long, CurrentGroup> result = new HashMap<>();
        captured.getValue().forEach(group -> assertNull(result.put(group.getUserId(), group), "Duplicate assignment"));
        return result;
    }
    private MockedStatic<LocalDate> fixedToday() {
        MockedStatic<LocalDate> dates = mockStatic(LocalDate.class, CALLS_REAL_METHODS);
        dates.when(() -> LocalDate.now(ZoneId.of("Australia/Sydney"))).thenReturn(MONDAY);
        return dates;
    }
    private static User user(Long id) { User user = new User(); user.setId(id); return user; }
    private static CurrentGroup group(Long id, Long groupId, Long lastGroupId, LocalDateTime week) {
        CurrentGroup group = new CurrentGroup(); group.setUserId(id); group.setGroupId(groupId); group.setLastGroupId(lastGroupId); group.setWeekStartAt(week); return group;
    }
}
