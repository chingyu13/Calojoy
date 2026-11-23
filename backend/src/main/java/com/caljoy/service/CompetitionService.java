package com.caljoy.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.caljoy.competition.CompetitionGroupMatcher;
import com.caljoy.dto.CurrentGroupMemberResponse;
import com.caljoy.dto.CurrentGroupResponse;
import com.caljoy.model.CurrentGroup;
import com.caljoy.model.Friendship;
import com.caljoy.model.User;
import com.caljoy.model.enums.FriendshipStatus;
import com.caljoy.repository.CurrentGroupRepository;
import com.caljoy.repository.FriendshipRepository;
import com.caljoy.repository.UserRepository;
import com.caljoy.repository.XpTransactionRepository;
import com.caljoy.repository.XpTransactionRepository.UserPoints;

@Service
public class CompetitionService {

    private final XpService xpService;
    private final CurrentGroupRepository currentGroupRepository;
    private final XpTransactionRepository xpTransactionRepository;


    private final UserRepository userRepository;
    private final FriendshipRepository friendshipRepository;

    private final CompetitionGroupMatcher competitionGroupMatcher;

    public CompetitionService(
            CurrentGroupRepository currentGroupRepository,
            XpTransactionRepository xpTransactionRepository,
            UserRepository userRepository,
            FriendshipRepository friendshipRepository,
            CompetitionGroupMatcher competitionGroupMatcher, XpService xpService
        ) {
        this.currentGroupRepository = currentGroupRepository;
        this.xpTransactionRepository = xpTransactionRepository;
        this.userRepository = userRepository;
        this.friendshipRepository = friendshipRepository;
        this.competitionGroupMatcher = competitionGroupMatcher;
        this.xpService = xpService;
    }

    @Transactional(readOnly = true)
    public CurrentGroupResponse getCurrentGroup(Long currentUserId) {
        CurrentGroup currentGroup = currentGroupRepository
            .findByUserId(currentUserId)
            .orElse(null);
        if (currentGroup == null) {
            return null;
        }

        List<CurrentGroup> groupMembers = currentGroupRepository
            .findMembersByGroupIdAndWeekStartAt(
                currentGroup.getGroupId(),
                currentGroup.getWeekStartAt()
            );
        if (groupMembers.isEmpty()) {
            return new CurrentGroupResponse(
                currentGroup.getGroupId(),
                currentGroup.getWeekStartAt(),
                List.of()
            );
        }

        List<Long> memberIds = groupMembers.stream()
            .map(CurrentGroup::getUserId)
            .toList();
        LocalDate startDate = currentGroup.getWeekStartAt().toLocalDate();
        LocalDate endDate = startDate.plusDays(7);

        Map<Long, Double> pointsByUserId = new HashMap<>();

        for (UserPoints userPoints : xpTransactionRepository
                .sumWeeklyPointsByUserIds(memberIds, startDate, endDate)) {
            pointsByUserId.put(userPoints.getUserId(), userPoints.getPoints());
        }

        List<CurrentGroupMemberResponse> members = groupMembers.stream()
            .map(member -> new CurrentGroupMemberResponse(
                member.getUserId(),
                member.getUser().getName(),
                xpService.getLevel(member.getUserId()),
                pointsByUserId.getOrDefault(member.getUserId(), 0.0),
                member.getUser().getAvatar()
            ))
            .toList();

        return new CurrentGroupResponse(
            currentGroup.getGroupId(),
            currentGroup.getWeekStartAt(),
            members
        );
    }

    @Transactional
    public void generateWeeklyGroups() {
        generateGroups(false);
    }

    // Admin "Regroup now": rebuilds this week's groups even if they already exist.
    @Transactional
    public void regroupNow() {
        generateGroups(true);
    }

    private void generateGroups(boolean force) {
        // Calculate Monday at midnight in Sydney time.
        LocalDateTime weekStartAt = LocalDate.now(
                java.time.ZoneId.of("Australia/Sydney"))
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            .atStartOfDay();

        // Load users who have finished their profile.
        List<User> users = userRepository.findByNameIsNotNull();

        if (users.isEmpty()) {
            return;
        }

        List<Long> userIds = users.stream()
            .map(User::getId)
            .toList();

        // Lock existing assignments while generating the new groups.
        List<CurrentGroup> existingGroups =
            currentGroupRepository.findAllForUpdate();

        // Groups are generated once per week, so a second run does nothing.
        boolean alreadyGenerated = existingGroups.stream()
            .anyMatch(group -> weekStartAt.equals(group.getWeekStartAt()));

        if (alreadyGenerated && !force) {
            return;
        }

        Map<Long, CurrentGroup> groupsByUserId = new HashMap<>();

        for (CurrentGroup group : existingGroups) {
            groupsByUserId.put(group.getUserId(), group);
        }

        // Load accepted friendships for the entire user pool.
        List<Friendship> friendships =
            friendshipRepository.findAcceptedBetweenUsers(
                userIds,
                FriendshipStatus.ACCEPTED
            );

        // Determine each user's group from the previous competition week.
        Map<Long, Long> previousGroupByUserId = new HashMap<>();

        for (User user : users) {
            CurrentGroup group = groupsByUserId.get(user.getId());

            Long previousGroupId = null;

            if (group != null) {
                // A regroup in the same week keeps last week's group as the previous one.
                previousGroupId = weekStartAt.equals(group.getWeekStartAt())
                    ? group.getLastGroupId()
                    : group.getGroupId();
            }

            previousGroupByUserId.put(user.getId(), previousGroupId);
        }

        // Generate the new group assignments.
        List<List<Long>> assignments =
            competitionGroupMatcher.matchGroups(
                userIds,
                previousGroupByUserId,
                friendships
            );

        validateAssignments(assignments, userIds);

        // Apply the assignments.
        for (int i = 0; i < assignments.size(); i++) {
            Long newGroupId = (long) i + 1;

            for (Long userId : assignments.get(i)) {
                CurrentGroup group = groupsByUserId.get(userId);

                if (group == null) {
                    // First competition assignment for this user.
                    group = new CurrentGroup();
                    group.setUserId(userId);
                    group.setLastGroupId(null);
                    groupsByUserId.put(userId, group);
                } else if (!weekStartAt.equals(group.getWeekStartAt())) {
                    // Remember the group from the previous week.
                    group.setLastGroupId(group.getGroupId());
                }

                group.setGroupId(newGroupId);
                group.setWeekStartAt(weekStartAt);
            }
        }

        // Persist all assignments in the current transaction.
        currentGroupRepository.saveAll(groupsByUserId.values());
    }

    private void validateAssignments(
            List<List<Long>> assignments,
            List<Long> userIds) {

        if (assignments == null) {
            throw new IllegalStateException("Assignments cannot be null");
        }

        Set<Long> expectedUserIds = new HashSet<>(userIds);
        Set<Long> assignedUserIds = new HashSet<>();

        for (List<Long> group : assignments) {

            for (Long userId : group) {
                if (userId == null || !assignedUserIds.add(userId)) {
                    throw new IllegalStateException(
                        "A user cannot be assigned more than once"
                    );
                }
            }
        }

        if (!assignedUserIds.equals(expectedUserIds)) {
            throw new IllegalStateException(
                "Every eligible user must be assigned exactly once"
            );
        }
    }

    
}
