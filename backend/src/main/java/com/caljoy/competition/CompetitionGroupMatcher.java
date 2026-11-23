
package com.caljoy.competition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.caljoy.model.Friendship;
import com.caljoy.model.enums.FriendshipStatus;

@Component
public class CompetitionGroupMatcher {

    private static final int GROUP_SIZE = 5;

    private static final double FRIEND_WEIGHT = 2.0;
    private static final double PREVIOUS_TEAMMATE_PENALTY = 1.0;

    private static final double TEMPERATURE = 1.0;

    private static final int WARMUP_ITERATIONS = 2_000;
    private static final int SAMPLE_ITERATIONS = 10_000;

    private final Random random;

    public CompetitionGroupMatcher() {
        this(new Random());
    }

    // Allows deterministic tests by supplying a seeded Random.
    public CompetitionGroupMatcher(Random random) {
        this.random = random;
    }

    public List<List<Long>> matchGroups(
            List<Long> userIds,
            Map<Long, Long> previousGroupByUserId,
            List<Friendship> friendships) {

        if (userIds.isEmpty()) {
            return new ArrayList<>();
        }

        Set<UserPair> friendPairs = new HashSet<>();

        for (Friendship friendship : friendships) {
            if (friendship.getStatus() != FriendshipStatus.ACCEPTED) {
                continue;
            }

            Long firstId = friendship.getRequester().getId();
            Long secondId = friendship.getReceiver().getId();

            friendPairs.add(UserPair.of(firstId, secondId));
        }

        List<List<Long>> groups = createInitialGroups(userIds);

        int groupCount = groups.size();

        // If everyone fits in one group, no swaps are possible.
        if (groupCount < 2) {
            return groups;
        }

        int totalIterations = WARMUP_ITERATIONS + SAMPLE_ITERATIONS;

        for (int iteration = 0;
                iteration < totalIterations;
                iteration++) {

            // Select two different groups uniformly at random.
            int firstGroupIndex = random.nextInt(groupCount);

            int secondGroupIndex = random.nextInt(groupCount - 1);

            if (secondGroupIndex >= firstGroupIndex) {
                secondGroupIndex++;
            }

            List<Long> firstGroup = groups.get(firstGroupIndex);
            List<Long> secondGroup = groups.get(secondGroupIndex);

            // Select one person from each group.
            int firstPersonIndex =
                random.nextInt(firstGroup.size());

            int secondPersonIndex =
                random.nextInt(secondGroup.size());

            Long firstUserId = firstGroup.get(firstPersonIndex);
            Long secondUserId = secondGroup.get(secondPersonIndex);

            // Calculate the score change without rescoring the whole network.
            double delta = calculateSwapDelta(
                firstUserId,
                secondUserId,
                firstGroup,
                secondGroup,
                friendPairs,
                previousGroupByUserId
            );

            boolean accept = delta >= 0.0;

            if (!accept) {
                double acceptanceProbability =
                    Math.exp(delta / TEMPERATURE);

                accept = random.nextDouble() < acceptanceProbability;
            }

            if (accept) {
                firstGroup.set(firstPersonIndex, secondUserId);
                secondGroup.set(secondPersonIndex, firstUserId);
            }
        }

        return groups;
    }

    private List<List<Long>> createInitialGroups(
            List<Long> userIds) {

        List<Long> shuffled = new ArrayList<>(userIds);
        Collections.shuffle(shuffled, random);

        int numberOfGroups =
            (shuffled.size() + GROUP_SIZE - 1) / GROUP_SIZE;

        int baseSize = shuffled.size() / numberOfGroups;
        int extraPeople = shuffled.size() % numberOfGroups;

        List<List<Long>> groups = new ArrayList<>();

        int offset = 0;

        for (int i = 0; i < numberOfGroups; i++) {
            int size = baseSize + (i < extraPeople ? 1 : 0);

            groups.add(new ArrayList<>(
                shuffled.subList(offset, offset + size)
            ));

            offset += size;
        }

        return groups;
    }

    private double calculateSwapDelta(
            Long firstUserId,
            Long secondUserId,
            List<Long> firstGroup,
            List<Long> secondGroup,
            Set<UserPair> friendPairs,
            Map<Long, Long> previousGroupByUserId) {

        double delta = 0.0;

        // First user leaves their original group.
        for (Long otherId : firstGroup) {
            if (!otherId.equals(firstUserId)) {
                delta -= relationshipScore(
                    firstUserId,
                    otherId,
                    friendPairs,
                    previousGroupByUserId
                );
            }
        }

        // First user joins the second group.
        for (Long otherId : secondGroup) {
            if (!otherId.equals(secondUserId)) {
                delta += relationshipScore(
                    firstUserId,
                    otherId,
                    friendPairs,
                    previousGroupByUserId
                );
            }
        }

        // Second user leaves their original group.
        for (Long otherId : secondGroup) {
            if (!otherId.equals(secondUserId)) {
                delta -= relationshipScore(
                    secondUserId,
                    otherId,
                    friendPairs,
                    previousGroupByUserId
                );
            }
        }

        // Second user joins the first group.
        for (Long otherId : firstGroup) {
            if (!otherId.equals(firstUserId)) {
                delta += relationshipScore(
                    secondUserId,
                    otherId,
                    friendPairs,
                    previousGroupByUserId
                );
            }
        }

        return delta;
    }

    private double relationshipScore(
            Long firstUserId,
            Long secondUserId,
            Set<UserPair> friendPairs,
            Map<Long, Long> previousGroupByUserId) {

        double score = 0.0;

        if (friendPairs.contains(
                UserPair.of(firstUserId, secondUserId))) {
            score += FRIEND_WEIGHT;
        }

        Long firstPreviousGroup =
            previousGroupByUserId.get(firstUserId);

        Long secondPreviousGroup =
            previousGroupByUserId.get(secondUserId);

        if (firstPreviousGroup != null
                && firstPreviousGroup.equals(secondPreviousGroup)) {
            score -= PREVIOUS_TEAMMATE_PENALTY;
        }

        return score;
    }

    // Treat (Alice, Bob) and (Bob, Alice) as the same pair.
    private record UserPair(Long first, Long second) {

        static UserPair of(Long first, Long second) {
            if (first <= second) {
                return new UserPair(first, second);
            }

            return new UserPair(second, first);
        }
    }
}
