package com.caljoy.integration.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import com.caljoy.model.enums.FriendshipStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import com.caljoy.competition.CompetitionGroupMatcher;
import com.caljoy.model.*;
import com.caljoy.repository.*;
import com.caljoy.service.*;

@DataJpaTest
@Import(CompetitionService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CompetitionGenerationIntegrationTest {
    @Autowired CompetitionService service;
    @Autowired UserRepository users;
    @Autowired FriendshipRepository friendships;
    @Autowired XpTransactionRepository ledger;
    @MockitoSpyBean CurrentGroupRepository groups;
    @MockitoBean CompetitionGroupMatcher matcher;
    @MockitoBean XpService xp;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired jakarta.persistence.EntityManager entityManager;
    private List<User> pool = List.of();
    private final List<Long> friendshipIds = new ArrayList<>();
    private TransactionTemplate transaction;
    private org.mockito.MockedStatic<LocalDate> dates;

    @BeforeEach void fixtures() {
        transaction = new TransactionTemplate(transactionManager);
        pool = transaction.execute(status -> {
            List<User> created = new ArrayList<>();
            for (int index = 0; index < 3; index++) {
                User user = new User(); user.setEmail("generation-" + index + "@example.com"); user.setPassword("encoded"); user.setName("Member " + index);
                created.add(users.saveAndFlush(user));
            }
            return created;
        });
        LocalDate fixedMonday = LocalDate.of(2026, 10, 5);
        dates = mockStatic(LocalDate.class, CALLS_REAL_METHODS);
        dates.when(() -> LocalDate.now(ZoneId.of("Australia/Sydney"))).thenReturn(fixedMonday);
    }
    @AfterEach void cleanup() {
        // Only this test's rows; every write is to Surefire's pinned memory H2.
        try {
            transaction.executeWithoutResult(status -> {
                friendships.deleteAllById(friendshipIds); friendships.flush();
                for (User user : pool) groups.deleteById(user.getId());
                groups.flush(); users.deleteAllById(pool.stream().map(User::getId).toList()); users.flush();
            });
        } finally { if (dates != null) dates.close(); }
    }
    @Test void secondRunInTheSameWeekKeepsTheExistingGroups() {
        List<Long> ids = pool.stream().map(User::getId).toList();
        when(matcher.matchGroups(anyList(), anyMap(), anyList())).thenReturn(List.of(ids));
        service.generateWeeklyGroups();
        LocalDateTime week = groups.findByUserId(ids.get(0)).orElseThrow().getWeekStartAt();
        assertEquals(DayOfWeek.MONDAY, week.getDayOfWeek()); assertEquals(LocalTime.MIDNIGHT, week.toLocalTime());

        service.generateWeeklyGroups();

        assertEquals(3, groups.findAll().size());
        ids.forEach(id -> { CurrentGroup group = groups.findByUserId(id).orElseThrow(); assertEquals(1L, group.getGroupId()); assertEquals(week, group.getWeekStartAt()); assertNull(group.getLastGroupId()); });
        verify(matcher, times(1)).matchGroups(anyList(), anyMap(), anyList());
        verify(groups, times(1)).saveAll(any());
    }
    @Test void usersWithoutAProfileAreNotGrouped() {
        User noProfile = transaction.execute(status -> {
            User user = new User(); user.setEmail("generation-no-profile@example.com"); user.setPassword("encoded");
            return users.saveAndFlush(user);
        });
        try {
            List<Long> ids = pool.stream().map(User::getId).toList();
            when(matcher.matchGroups(anyList(), anyMap(), anyList())).thenReturn(List.of(ids));
            service.generateWeeklyGroups();
            ArgumentCaptor<List<Long>> passedIds = ArgumentCaptor.captor();
            verify(matcher).matchGroups(passedIds.capture(), anyMap(), anyList());
            assertEquals(new HashSet<>(ids), new HashSet<>(passedIds.getValue()));
            assertTrue(groups.findByUserId(noProfile.getId()).isEmpty());
        } finally {
            transaction.executeWithoutResult(status -> { users.deleteById(noProfile.getId()); users.flush(); });
        }
    }
    @Test void generationPassesOnlyAcceptedPersistedFriendshipsToMatcher() {
        Set<Long> acceptedIds = seedFriendships();
        DatabaseState before = databaseState();
        List<Long> ids = pool.stream().map(User::getId).toList();
        when(matcher.matchGroups(anyList(), anyMap(), anyList())).thenReturn(List.of(ids));

        service.generateWeeklyGroups();

        assertMatcherInputs(acceptedIds, null);
        DatabaseState after = databaseState();
        assertEquals(before.friendships(), after.friendships());
        assertEquals(before.userCount(), after.userCount());
        assertEquals(before.ledgerCount(), after.ledgerCount());
        assertEquals(new HashSet<>(ids), after.groups().keySet());
        for (GroupState group : after.groups().values()) {
            assertEquals(1L, group.groupId()); assertNull(group.previousGroupId());
            assertEquals(LocalDate.of(2026, 10, 5).atStartOfDay(), group.week());
        }
        verify(groups).saveAll(any()); verifyNoInteractions(xp);
    }
    @Test void rejectedGenerationWithPersistedFriendshipsLeavesDatabaseStateUnchanged() {
        Set<Long> acceptedIds = seedFriendships();
        Long existingId = pool.get(0).getId();
        transaction.executeWithoutResult(status -> {
            CurrentGroup old = new CurrentGroup(); old.setUserId(existingId);
            old.setUser(entityManager.getReference(User.class, existingId));
            old.setGroupId(99L); old.setLastGroupId(88L);
            old.setWeekStartAt(LocalDate.of(2020, 1, 6).atStartOfDay());
            entityManager.persist(old); entityManager.flush();
        });
        DatabaseState before = databaseState();
        when(matcher.matchGroups(anyList(), anyMap(), anyList())).thenReturn(List.of(List.of(
            existingId, existingId, pool.get(1).getId(), pool.get(2).getId())));

        IllegalStateException failure = assertThrows(IllegalStateException.class, service::generateWeeklyGroups);

        assertEquals("A user cannot be assigned more than once", failure.getMessage());
        assertMatcherInputs(acceptedIds, 99L);
        verify(groups, never()).saveAll(any()); verifyNoInteractions(xp);
        assertEquals(before, databaseState(), "Rejected generation must not mutate groups, friendships, users or XP rows");
    }
    @Test void postFlushFailureRollsBackChangedRowsAndNewAssignmentsAcrossRealTransactions() {
        Long existingId = pool.get(0).getId();
        LocalDateTime oldWeek = LocalDate.of(2020, 1, 6).atStartOfDay();
        transaction.executeWithoutResult(status -> {
            CurrentGroup old = new CurrentGroup(); old.setUserId(existingId); old.setUser(entityManager.getReference(User.class, existingId));
            old.setGroupId(99L); old.setLastGroupId(88L); old.setWeekStartAt(oldWeek); entityManager.persist(old); entityManager.flush();
        });
        when(matcher.matchGroups(anyList(), anyMap(), anyList())).thenReturn(List.of(pool.stream().map(User::getId).toList()));
        IllegalStateException failure = new IllegalStateException("simulated post-flush storage failure");
        org.mockito.stubbing.Answer<?> realRepository = mockingDetails(groups).getMockCreationSettings().getDefaultAnswer();
        java.util.concurrent.atomic.AtomicBoolean writesFlushed = new java.util.concurrent.atomic.AtomicBoolean();
        doAnswer(invocation -> {
            realRepository.answer(invocation);
            groups.flush();
            // Inspect flushed SQL directly; freshly merged read-only associations need a new persistence context.
            assertEquals(1L, entityManager.createNativeQuery("select group_id from current_group where user_id = :id", Long.class)
                .setParameter("id", existingId).getSingleResult());
            assertEquals(1L, entityManager.createNativeQuery("select count(*) from current_group where user_id = :id", Long.class)
                .setParameter("id", pool.get(1).getId()).getSingleResult());
            writesFlushed.set(true);
            throw failure;
        }).when(groups).saveAll(any());
        assertSame(failure, assertThrows(IllegalStateException.class, service::generateWeeklyGroups));
        assertTrue(writesFlushed.get(), "Failure must occur after real changed and new rows were flushed");
        CurrentGroup unchanged = groups.findByUserId(existingId).orElseThrow();
        assertEquals(99L, unchanged.getGroupId()); assertEquals(88L, unchanged.getLastGroupId()); assertEquals(oldWeek, unchanged.getWeekStartAt());
        assertTrue(groups.findByUserId(pool.get(1).getId()).isEmpty()); assertTrue(groups.findByUserId(pool.get(2).getId()).isEmpty());
        assertEquals(1, groups.findAll().size());
    }
    private Set<Long> seedFriendships() {
        return transaction.execute(status -> {
            Friendship forward = saveFriendship(0, 1, FriendshipStatus.ACCEPTED);
            Friendship reverse = saveFriendship(2, 0, FriendshipStatus.ACCEPTED);
            saveFriendship(1, 2, FriendshipStatus.PENDING);
            saveFriendship(2, 1, FriendshipStatus.REJECTED);
            return Set.of(forward.getFriendshipId(), reverse.getFriendshipId());
        });
    }
    private Friendship saveFriendship(int requester, int receiver, FriendshipStatus status) {
        Friendship friendship = new Friendship(); friendship.setRequester(pool.get(requester));
        friendship.setReceiver(pool.get(receiver)); friendship.setStatus(status);
        Friendship saved = friendships.saveAndFlush(friendship); friendshipIds.add(saved.getFriendshipId());
        return saved;
    }
    private void assertMatcherInputs(Set<Long> expectedFriendships, Long existingPreviousGroup) {
        ArgumentCaptor<List<Long>> ids = ArgumentCaptor.captor();
        ArgumentCaptor<Map<Long, Long>> previous = ArgumentCaptor.captor();
        ArgumentCaptor<List<Friendship>> friends = ArgumentCaptor.captor();
        verify(matcher).matchGroups(ids.capture(), previous.capture(), friends.capture());
        Set<Long> expectedUsers = new HashSet<>(pool.stream().map(User::getId).toList());
        assertEquals(pool.size(), ids.getValue().size()); assertEquals(expectedUsers, new HashSet<>(ids.getValue()));
        Map<Long, Long> expectedPrevious = new HashMap<>();
        pool.forEach(user -> expectedPrevious.put(user.getId(), null));
        expectedPrevious.put(pool.get(0).getId(), existingPreviousGroup);
        assertEquals(expectedPrevious, previous.getValue());
        assertEquals(expectedFriendships.size(), friends.getValue().size());
        assertEquals(expectedFriendships, new HashSet<>(friends.getValue().stream().map(Friendship::getFriendshipId).toList()));
        for (Friendship friendship : friends.getValue()) {
            assertEquals(FriendshipStatus.ACCEPTED, friendship.getStatus());
            assertTrue(expectedUsers.contains(friendship.getRequester().getId()));
            assertTrue(expectedUsers.contains(friendship.getReceiver().getId()));
        }
        assertEquals(Set.of(List.of(pool.get(0).getId(), pool.get(1).getId()),
            List.of(pool.get(2).getId(), pool.get(0).getId())),
            new HashSet<>(friends.getValue().stream()
                .map(friendship -> List.of(friendship.getRequester().getId(), friendship.getReceiver().getId())).toList()));
    }
    private DatabaseState databaseState() {
        // Each snapshot is read in a fresh transaction, independent of generation's transaction.
        return transaction.execute(status -> {
            Map<Long, GroupState> assignments = new HashMap<>();
            groups.findAll().forEach(group -> assignments.put(group.getUserId(),
                new GroupState(group.getGroupId(), group.getLastGroupId(), group.getWeekStartAt())));
            Map<Long, FriendshipState> relationships = new HashMap<>();
            friendships.findAll().forEach(friendship -> relationships.put(friendship.getFriendshipId(),
                new FriendshipState(friendship.getRequester().getId(), friendship.getReceiver().getId(),
                    friendship.getStatus(), friendship.getCreatedAt(), friendship.getStatusUpdateAt())));
            return new DatabaseState(assignments, relationships, users.count(), ledger.count());
        });
    }
    private record GroupState(Long groupId, Long previousGroupId, LocalDateTime week) {}
    private record FriendshipState(Long requester, Long receiver, FriendshipStatus status,
        LocalDateTime createdAt, LocalDateTime updatedAt) {}
    private record DatabaseState(Map<Long, GroupState> groups, Map<Long, FriendshipState> friendships,
        long userCount, long ledgerCount) {}
}
