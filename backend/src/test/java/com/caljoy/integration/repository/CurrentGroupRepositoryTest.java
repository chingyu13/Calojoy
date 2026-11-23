package com.caljoy.integration.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import com.caljoy.model.CurrentGroup;
import com.caljoy.model.User;
import com.caljoy.repository.CurrentGroupRepository;
import com.caljoy.repository.UserRepository;

@DataJpaTest
class CurrentGroupRepositoryTest {

    private static final LocalDateTime WEEK_START =
        LocalDateTime.of(2026, 9, 14, 0, 0);

    @Autowired
    private CurrentGroupRepository currentGroupRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void findsCurrentGroupByUserIdWithAssociatedUser() {
        User alice = saveUser("current-alice", "Alice");
        saveCurrentGroup(alice, 10L, WEEK_START);

        CurrentGroup result = currentGroupRepository
            .findByUserId(alice.getId())
            .orElseThrow();

        assertEquals(alice.getId(), result.getUserId());
        assertEquals(10L, result.getGroupId());
        assertEquals(WEEK_START, result.getWeekStartAt());
        assertEquals("Alice", result.getUser().getName());
    }

    @Test
    void findsOnlyMembersFromSameGroupAndWeek() {
        User alice = saveUser("member-alice", "Alice");
        User bob = saveUser("member-bob", "Bob");
        User otherGroup = saveUser("other-group", "Other Group");
        User otherWeek = saveUser("other-week", "Other Week");

        saveCurrentGroup(alice, 10L, WEEK_START);
        saveCurrentGroup(bob, 10L, WEEK_START);
        saveCurrentGroup(otherGroup, 11L, WEEK_START);
        saveCurrentGroup(otherWeek, 10L, WEEK_START.plusWeeks(1));

        List<CurrentGroup> result = currentGroupRepository
            .findMembersByGroupIdAndWeekStartAt(10L, WEEK_START);

        assertEquals(2, result.size());
        assertEquals(
            Set.of(alice.getId(), bob.getId()),
            result.stream()
                .map(CurrentGroup::getUserId)
                .collect(Collectors.toSet())
        );
        assertEquals(
            Set.of("Alice", "Bob"),
            result.stream()
                .map(group -> group.getUser().getName())
                .collect(Collectors.toSet())
        );
    }

    private User saveUser(String username, String name) {
        User user = new User();
        user.setEmail(username + "@example.com");
        user.setUsername(username);
        user.setName(name);
        user.setPassword("encoded-password");
        return userRepository.saveAndFlush(user);
    }

    private CurrentGroup saveCurrentGroup(
            User user,
            Long groupId,
            LocalDateTime weekStartAt) {
        CurrentGroup currentGroup = new CurrentGroup();
        currentGroup.setUserId(user.getId());
        currentGroup.setUser(user);
        currentGroup.setGroupId(groupId);
        currentGroup.setWeekStartAt(weekStartAt);
        return entityManager.persistAndFlush(currentGroup);
    }
}
