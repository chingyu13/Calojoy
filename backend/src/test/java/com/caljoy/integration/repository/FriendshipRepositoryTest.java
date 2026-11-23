package com.caljoy.integration.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import com.caljoy.model.Friendship;
import com.caljoy.model.User;
import com.caljoy.model.enums.FriendshipStatus;
import com.caljoy.repository.FriendshipRepository;
import com.caljoy.repository.UserRepository;

@DataJpaTest
class FriendshipRepositoryTest {

    private static final List<FriendshipStatus> ACTIVE_STATUSES = List.of(
        FriendshipStatus.PENDING,
        FriendshipStatus.ACCEPTED
    );

    @Autowired
    private FriendshipRepository friendshipRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private jakarta.persistence.EntityManager entityManager;

    @Test
    void createdAtIsGeneratedByDatabaseAndStatusUpdateAtStartsNull() {
        User alice = saveUser("timestamp-alice");
        User bob = saveUser("timestamp-bob");

        Friendship friendship = saveFriendship(
            alice,
            bob,
            FriendshipStatus.PENDING
        );

        assertNotNull(friendship.getCreatedAt());
        assertNull(friendship.getStatusUpdateAt());
    }

    @Test
    void activePairLookupFindsReverseDirectionAndExcludesRejectedHistory() {
        User alice = saveUser("alice");
        User bob = saveUser("bob");
        saveFriendship(alice, bob, FriendshipStatus.REJECTED);
        Friendship reversePending = saveFriendship(
            bob,
            alice,
            FriendshipStatus.PENDING
        );

        List<Friendship> result = friendshipRepository
            .findActiveBetweenForUpdate(
                alice.getId(),
                bob.getId(),
                ACTIVE_STATUSES
        );

        assertEquals(1, result.size());
        assertEquals(
            reversePending.getFriendshipId(),
            result.get(0).getFriendshipId()
        );
    }

    @Test
    void visibleLookupIncludesBothDirectionsAndExcludesRejectedAndUnrelatedRows() {
        User current = saveUser("current");
        User bob = saveUser("visible-bob");
        User carol = saveUser("visible-carol");
        User dave = saveUser("hidden-dave");
        Friendship accepted = saveFriendship(
            carol,
            current,
            FriendshipStatus.ACCEPTED
        );
        Friendship pending = saveFriendship(
            current,
            bob,
            FriendshipStatus.PENDING
        );
        saveFriendship(current, dave, FriendshipStatus.REJECTED);
        saveFriendship(bob, carol, FriendshipStatus.PENDING);

        List<Friendship> result = friendshipRepository.findVisibleByUserId(
            current.getId(),
            ACTIVE_STATUSES
        );

        assertEquals(2, result.size());
        assertEquals(pending.getFriendshipId(), result.get(0).getFriendshipId());
        assertEquals(accepted.getFriendshipId(), result.get(1).getFriendshipId());
    }

    @Test
    void acceptedPoolLookupIncludesBothDirectionsAndExcludesNonAcceptedAndOutsideEndpoints() {
        User alice = saveUser("pool-alice");
        User bob = saveUser("pool-bob");
        User carol = saveUser("pool-carol");
        User outsider = saveUser("pool-outsider");
        User otherOutsider = saveUser("pool-other-outsider");
        Friendship forward = saveFriendship(alice, bob, FriendshipStatus.ACCEPTED);
        Friendship reverse = saveFriendship(carol, alice, FriendshipStatus.ACCEPTED);
        saveFriendship(bob, carol, FriendshipStatus.PENDING);
        saveFriendship(alice, carol, FriendshipStatus.REJECTED);
        saveFriendship(bob, outsider, FriendshipStatus.ACCEPTED);
        saveFriendship(outsider, carol, FriendshipStatus.ACCEPTED);
        saveFriendship(outsider, otherOutsider, FriendshipStatus.ACCEPTED);
        Set<Long> pool = Set.of(alice.getId(), bob.getId(), carol.getId());
        Set<Long> expected = Set.of(forward.getFriendshipId(), reverse.getFriendshipId());
        long userCount = userRepository.count();
        long friendshipCount = friendshipRepository.count();
        entityManager.flush();
        entityManager.clear();

        List<Friendship> result = friendshipRepository.findAcceptedBetweenUsers(pool, FriendshipStatus.ACCEPTED);

        assertEquals(2, result.size());
        assertEquals(expected, result.stream().map(Friendship::getFriendshipId).collect(Collectors.toSet()));
        for (Friendship friendship : result) {
            assertEquals(FriendshipStatus.ACCEPTED, friendship.getStatus());
            assertTrue(pool.contains(friendship.getRequester().getId()));
            assertTrue(pool.contains(friendship.getReceiver().getId()));
        }
        assertEquals(userCount, userRepository.count());
        assertEquals(friendshipCount, friendshipRepository.count());
    }

    private User saveUser(String username) {
        User user = new User();
        user.setEmail(username + "@example.com");
        user.setUsername(username);
        user.setName(username);
        user.setPassword("encoded-password");
        return userRepository.saveAndFlush(user);
    }

    private Friendship saveFriendship(
            User requester,
            User receiver,
            FriendshipStatus status) {
        Friendship friendship = new Friendship();
        friendship.setRequester(requester);
        friendship.setReceiver(receiver);
        friendship.setStatus(status);
        return friendshipRepository.saveAndFlush(friendship);
    }
}
