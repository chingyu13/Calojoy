package com.caljoy.unit.service;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import com.caljoy.competition.CompetitionGroupMatcher;
import com.caljoy.model.Friendship;
import com.caljoy.model.User;
import com.caljoy.model.enums.FriendshipStatus;

class CompetitionGroupMatcherTest {
    private static final List<Long> SIX = List.of(1L, 2L, 3L, 4L, 5L, 6L);
    private static final long[] SEEDS = {0, 7, 19, 5619};

    @ParameterizedTest @ValueSource(ints = {0, 1, 5, 6, 10, 11})
    void assignsEveryEligibleUserOnceIntoBalancedGroupsOfAtMostFive(int count) {
        List<Long> users = LongStream.rangeClosed(1, count).boxed().toList();
        List<List<Long>> groups = new CompetitionGroupMatcher(new Random(5619)).matchGroups(users, Map.of(), List.of());
        assertEquals((count + 4) / 5, groups.size());
        List<Long> members = groups.stream().flatMap(List::stream).toList();
        assertEquals(count, members.size());
        assertEquals(new HashSet<>(users), new HashSet<>(members));
        assertTrue(groups.stream().allMatch(group -> !group.isEmpty() && group.size() <= 5));
        if (count > 0) {
            IntSummaryStatistics sizes = groups.stream().mapToInt(List::size).summaryStatistics();
            assertTrue(sizes.getMax() - sizes.getMin() <= 1);
        }
        assertEquals(LongStream.rangeClosed(1, count).boxed().toList(), users, "Caller input must not be shuffled in place");
    }
    @Test void acceptedFriendPairHasSameWeightInEitherDirectionAndImprovingSwapIsAccepted() {
        boolean improvedFromSeparateGroups = false;
        for (long seed : SEEDS) {
            DecisionRandom forward = new DecisionRandom(seed, Math.nextDown(1.0));
            DecisionRandom reverse = new DecisionRandom(seed, Math.nextDown(1.0));
            List<List<Long>> result = match(forward, Map.of(), List.of(friendship(1, 2, FriendshipStatus.ACCEPTED)));
            assertTrue(together(result, 1L, 2L), "Improvement must be retained when worse swaps are rejected");
            assertEquals(result, match(reverse, Map.of(), List.of(friendship(2, 1, FriendshipStatus.ACCEPTED))));
            assertTrue(forward.adverseDraws > 0, "The seeded fixture must exercise worse-score decisions");
            improvedFromSeparateGroups |= !initiallyTogether(seed, 1L, 2L);
        }
        assertTrue(improvedFromSeparateGroups, "At least one fixture must require an improving swap");
    }
    @ParameterizedTest @ValueSource(strings = {"PENDING", "REJECTED"})
    void unacceptedFriendshipsDoNotAffectScoreOrAcceptance(String status) {
        for (long seed : SEEDS) {
            DecisionRandom baseline = new DecisionRandom(seed, 0.0);
            DecisionRandom withUnrelated = new DecisionRandom(seed, 0.0);
            List<Friendship> ignored = List.of(
                friendship(1, 2, FriendshipStatus.valueOf(status)),
                friendship(1, 99, FriendshipStatus.ACCEPTED),
                friendship(99, 100, FriendshipStatus.ACCEPTED));
            assertEquals(match(baseline, Map.of(), List.of()), match(withUnrelated, Map.of(), ignored));
            assertEquals(0, withUnrelated.adverseDraws, "Non-eligible edges cannot create a negative score delta");
        }
    }
    @Test void losingTwoFriendScorePointsRejectsDrawAboveExpMinusTwoAndAcceptsBelowIt() {
        List<Friendship> friends = List.of(friendship(1, 2, FriendshipStatus.ACCEPTED));
        boolean observedAcceptedSeparation = false;
        for (long seed : SEEDS) {
            DecisionRandom rejected = new DecisionRandom(seed, 0.15); // Above exp(-2).
            DecisionRandom accepted = new DecisionRandom(seed, 0.13); // Below exp(-2).
            assertTrue(together(match(rejected, Map.of(), friends), 1L, 2L));
            observedAcceptedSeparation |= !together(match(accepted, Map.of(), friends), 1L, 2L);
            assertTrue(rejected.adverseDraws > 0);
            assertTrue(accepted.adverseDraws > 0);
        }
        assertTrue(observedAcceptedSeparation, "A below-threshold draw must allow a lower-score result");
    }
    @Test void previousTeammatePenaltyOffsetsOnePointOfFriendWeightInAcceptance() {
        List<Friendship> friends = List.of(friendship(1, 2, FriendshipStatus.ACCEPTED));
        boolean observedPenaltyEffect = false;
        for (long seed : SEEDS) {
            // 0.2 lies between exp(-2) and exp(-1): the previous-team penalty
            // changes whether losing this friend relationship can be accepted.
            DecisionRandom differentPrevious = new DecisionRandom(seed, 0.2);
            DecisionRandom samePrevious = new DecisionRandom(seed, 0.2);
            assertTrue(together(match(differentPrevious, Map.of(1L, 7L, 2L, 8L), friends), 1L, 2L));
            observedPenaltyEffect |= !together(match(samePrevious, Map.of(1L, 7L, 2L, 7L), friends), 1L, 2L);
            assertTrue(differentPrevious.adverseDraws > 0);
            assertTrue(samePrevious.adverseDraws > 0);
        }
        assertTrue(observedPenaltyEffect, "The one-point penalty must change the worse-score acceptance outcome");
    }
    @Test void seededResultsAreRepeatableWithMixedPreviousAssignmentsAndFriends() {
        Map<Long, Long> previous = new HashMap<>();
        previous.put(1L, 1L); previous.put(2L, 1L); previous.put(3L, null); previous.put(5L, 2L);
        List<Friendship> friends = List.of(friendship(6, 1, FriendshipStatus.ACCEPTED), friendship(2, 5, FriendshipStatus.PENDING));
        assertEquals(new CompetitionGroupMatcher(new Random(19)).matchGroups(SIX, previous, friends),
            new CompetitionGroupMatcher(new Random(19)).matchGroups(SIX, previous, friends));
    }
    private static Friendship friendship(long first, long second, FriendshipStatus status) {
        User a = new User(); a.setId(first); User b = new User(); b.setId(second);
        Friendship friendship = new Friendship(); friendship.setRequester(a); friendship.setReceiver(b); friendship.setStatus(status);
        return friendship;
    }
    private static List<List<Long>> match(Random random, Map<Long, Long> previous, List<Friendship> friends) {
        List<List<Long>> result = new CompetitionGroupMatcher(random).matchGroups(SIX, previous, friends);
        List<Long> members = result.stream().flatMap(List::stream).toList();
        assertEquals(SIX.size(), members.size());
        assertEquals(new HashSet<>(SIX), new HashSet<>(members));
        assertEquals(2, result.size());
        assertTrue(result.stream().allMatch(group -> group.size() == 3));
        return result;
    }
    private static boolean together(List<List<Long>> groups, Long first, Long second) {
        return groups.stream().anyMatch(group -> group.contains(first) && group.contains(second));
    }
    private static boolean initiallyTogether(long seed, Long first, Long second) {
        // Reproduce only the seeded initialization fixture, without counting
        // shuffle calls or scripting the indices of subsequent swap proposals.
        List<Long> shuffled = new ArrayList<>(SIX);
        Collections.shuffle(shuffled, new Random(seed));
        return together(List.of(shuffled.subList(0, 3), shuffled.subList(3, 6)), first, second);
    }
    /** Seeded integer proposals; the acceptance draw is independent of its invocation count. */
    private static final class DecisionRandom extends Random {
        private int adverseDraws;
        private final double decisionDraw;
        DecisionRandom(long seed, double decisionDraw) { super(seed); this.decisionDraw = decisionDraw; }
        @Override public double nextDouble() { adverseDraws++; return decisionDraw; }
    }
}
