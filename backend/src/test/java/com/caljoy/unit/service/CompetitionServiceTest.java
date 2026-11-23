package com.caljoy.unit.service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.caljoy.dto.CurrentGroupMemberResponse;
import com.caljoy.dto.CurrentGroupResponse;
import com.caljoy.model.CurrentGroup;
import com.caljoy.model.User;
import com.caljoy.repository.CurrentGroupRepository;
import com.caljoy.repository.XpTransactionRepository;
import com.caljoy.repository.XpTransactionRepository.UserPoints;
import com.caljoy.service.CompetitionService;
import com.caljoy.service.XpService;

@ExtendWith(MockitoExtension.class)
class CompetitionServiceTest {

    private static final Long CURRENT_USER_ID = 10L;
    private static final Long GROUP_ID = 77L;
    private static final LocalDateTime WEEK_START_AT =
        LocalDateTime.of(2026, 9, 14, 5, 30);

    @Mock
    private CurrentGroupRepository currentGroupRepository;

    @Mock
    private XpTransactionRepository xpTransactionRepository;

    @Mock
    private XpService xpService;

    @InjectMocks
    private CompetitionService competitionService;

    @Test
    void getCurrentGroupReturnsNullWithoutQueryingMembersOrPointsWhenUnassigned() {
        when(currentGroupRepository.findByUserId(CURRENT_USER_ID))
            .thenReturn(Optional.empty());

        CurrentGroupResponse result = competitionService.getCurrentGroup(
            CURRENT_USER_ID
        );

        assertNull(result);
        verify(currentGroupRepository).findByUserId(CURRENT_USER_ID);
        verify(
            currentGroupRepository,
            never()
        ).findMembersByGroupIdAndWeekStartAt(GROUP_ID, WEEK_START_AT);
        verifyNoInteractions(xpTransactionRepository, xpService);
        verifyNoMoreInteractions(currentGroupRepository);
    }

    @Test
    void getCurrentGroupMapsMembersAndWeeklyPointsWithoutSorting() {
        Long aliceId = 20L;
        Long bobId = 30L;
        CurrentGroup assignment = currentGroup(
            CURRENT_USER_ID,
            GROUP_ID,
            WEEK_START_AT,
            "Current User"
        );
        CurrentGroup bob = currentGroup(
            bobId,
            GROUP_ID,
            WEEK_START_AT,
            null
        );
        CurrentGroup alice = currentGroup(
            aliceId,
            GROUP_ID,
            WEEK_START_AT,
            "Alice"
        );
        LocalDate startDate = WEEK_START_AT.toLocalDate();
        LocalDate endDate = startDate.plusDays(7);
        UserPoints alicePoints = userPoints(aliceId, 12.5);

        when(currentGroupRepository.findByUserId(CURRENT_USER_ID))
            .thenReturn(Optional.of(assignment));
        when(currentGroupRepository.findMembersByGroupIdAndWeekStartAt(
                GROUP_ID,
                WEEK_START_AT))
            .thenReturn(List.of(bob, alice));
        when(xpTransactionRepository.sumWeeklyPointsByUserIds(
                List.of(bobId, aliceId),
                startDate,
                endDate))
            .thenReturn(List.of(alicePoints));

        when(xpService.getLevel(bobId)).thenReturn(3);
        when(xpService.getLevel(aliceId)).thenReturn(2);

        CurrentGroupResponse result = competitionService.getCurrentGroup(
            CURRENT_USER_ID
        );

        assertAll(
            () -> assertEquals(GROUP_ID, result.groupId()),
            () -> assertEquals(WEEK_START_AT, result.weekStartAt()),
            () -> assertEquals(2, result.members().size()),
            () -> assertMember(
                result.members().get(0),
                bobId,
                null,
                3,
                0.0
            ),
            () -> assertMember(
                result.members().get(1),
                aliceId,
                "Alice",
                2,
                12.5
            )
        );
        verify(currentGroupRepository).findByUserId(CURRENT_USER_ID);
        verify(currentGroupRepository).findMembersByGroupIdAndWeekStartAt(
            GROUP_ID,
            WEEK_START_AT
        );
        verify(xpTransactionRepository).sumWeeklyPointsByUserIds(
            List.of(bobId, aliceId),
            startDate,
            endDate
        );
        verify(xpService).getLevel(bobId);
        verify(xpService).getLevel(aliceId);
        verifyNoMoreInteractions(xpService);
        verifyNoMoreInteractions(
            currentGroupRepository,
            xpTransactionRepository
        );
    }

    @Test
    void getCurrentGroupReturnsEmptyMembersWithoutQueryingPoints() {
        CurrentGroup assignment = currentGroup(
            CURRENT_USER_ID,
            GROUP_ID,
            WEEK_START_AT,
            "Current User"
        );
        when(currentGroupRepository.findByUserId(CURRENT_USER_ID))
            .thenReturn(Optional.of(assignment));
        when(currentGroupRepository.findMembersByGroupIdAndWeekStartAt(
                GROUP_ID,
                WEEK_START_AT))
            .thenReturn(List.of());

        CurrentGroupResponse result = competitionService.getCurrentGroup(
            CURRENT_USER_ID
        );

        assertAll(
            () -> assertEquals(GROUP_ID, result.groupId()),
            () -> assertEquals(WEEK_START_AT, result.weekStartAt()),
            () -> assertEquals(List.of(), result.members())
        );
        verify(currentGroupRepository).findByUserId(CURRENT_USER_ID);
        verify(currentGroupRepository).findMembersByGroupIdAndWeekStartAt(
            GROUP_ID,
            WEEK_START_AT
        );
        verifyNoInteractions(xpTransactionRepository, xpService);
        verifyNoMoreInteractions(currentGroupRepository);
    }

    private static CurrentGroup currentGroup(
            Long userId,
            Long groupId,
            LocalDateTime weekStartAt,
            String name) {
        User user = new User();
        user.setId(userId);
        user.setName(name);

        CurrentGroup currentGroup = new CurrentGroup();
        currentGroup.setUserId(userId);
        currentGroup.setUser(user);
        currentGroup.setGroupId(groupId);
        currentGroup.setWeekStartAt(weekStartAt);
        return currentGroup;
    }

    private static UserPoints userPoints(Long userId, Double points) {
        UserPoints userPoints = mock(UserPoints.class);
        when(userPoints.getUserId()).thenReturn(userId);
        when(userPoints.getPoints()).thenReturn(points);
        return userPoints;
    }

    private static void assertMember(
            CurrentGroupMemberResponse member,
            Long userId,
            String name,
            int level,
            Double points) {
        assertAll(
            () -> assertEquals(userId, member.userId()),
            () -> assertEquals(name, member.name()),
            () -> assertEquals(level, member.level()),
            () -> assertEquals(points, member.points())
        );
    }
}
