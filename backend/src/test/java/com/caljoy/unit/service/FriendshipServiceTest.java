package com.caljoy.unit.service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.dto.FriendActivityResponse;
import com.caljoy.dto.FriendshipCreateRequest;
import com.caljoy.dto.FriendshipDecisionRequest;
import com.caljoy.dto.FriendshipResponse;
import com.caljoy.model.ActivityLog;
import com.caljoy.model.ActivityReference;
import com.caljoy.model.Friendship;
import com.caljoy.model.User;
import com.caljoy.model.enums.FriendshipStatus;
import com.caljoy.repository.ActivityLogRepository;
import com.caljoy.repository.FriendshipRepository;
import com.caljoy.repository.UserRepository;
import com.caljoy.service.FriendshipService;

@ExtendWith(MockitoExtension.class)
class FriendshipServiceTest {

    private static final Long CURRENT_USER_ID = 10L;
    private static final Long RECEIVER_ID = 20L;
    private static final Long FRIENDSHIP_ID = 100L;

    @Mock
    private FriendshipRepository friendshipRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ActivityLogRepository activityLogRepository;

    @InjectMocks
    private FriendshipService friendshipService;

    @Test
    void createFriendRequestCreatesPendingFriendshipInRequestedDirection() {
        User currentUser = user(CURRENT_USER_ID, "Current User");
        User receiver = user(RECEIVER_ID, "Receiver User");
        stubLockedUsers(currentUser, receiver);
        when(friendshipRepository.findActiveBetweenForUpdate(
                eq(CURRENT_USER_ID),
                eq(RECEIVER_ID),
                activeStatuses()))
            .thenReturn(List.of());
        assignIdOnSave(FRIENDSHIP_ID);

        FriendshipResponse response = friendshipService.createFriendRequest(
            CURRENT_USER_ID,
            new FriendshipCreateRequest(RECEIVER_ID)
        );

        ArgumentCaptor<Friendship> savedCaptor = ArgumentCaptor.forClass(
            Friendship.class
        );
        verify(friendshipRepository).save(savedCaptor.capture());
        Friendship saved = savedCaptor.getValue();
        assertAll(
            () -> assertSame(currentUser, saved.getRequester()),
            () -> assertSame(receiver, saved.getReceiver()),
            () -> assertEquals(FriendshipStatus.PENDING, saved.getStatus()),
            () -> assertNull(saved.getCreatedAt()),
            () -> assertNull(saved.getStatusUpdateAt()),
            () -> assertEquals(FRIENDSHIP_ID.toString(), response.id()),
            () -> assertEquals(CURRENT_USER_ID, response.requester().userId()),
            () -> assertEquals(RECEIVER_ID, response.receiver().userId()),
            () -> assertEquals(FriendshipStatus.PENDING, response.status())
        );
    }

    @Test
    void createFriendRequestRejectsSelfRequestWithoutSaving() {
        ResponseStatusException exception = assertStatus(
            HttpStatus.BAD_REQUEST,
            () -> friendshipService.createFriendRequest(
                CURRENT_USER_ID,
                new FriendshipCreateRequest(CURRENT_USER_ID)
            )
        );

        assertNotNull(exception.getReason());
        verify(friendshipRepository, never()).save(any(Friendship.class));
        verifyNoInteractions(userRepository);
    }

    @Test
    void createFriendRequestReturnsNotFoundWhenReceiverDoesNotExist() {
        User currentUser = user(CURRENT_USER_ID, "Current User");
        when(userRepository.findByIdForUpdate(CURRENT_USER_ID))
            .thenReturn(Optional.of(currentUser));
        when(userRepository.findByIdForUpdate(RECEIVER_ID))
            .thenReturn(Optional.empty());

        assertStatus(
            HttpStatus.NOT_FOUND,
            () -> friendshipService.createFriendRequest(
                CURRENT_USER_ID,
                new FriendshipCreateRequest(RECEIVER_ID)
            )
        );

        verify(friendshipRepository, never())
            .findActiveBetweenForUpdate(any(), any(), any());
        verify(friendshipRepository, never()).save(any(Friendship.class));
    }

    @Test
    void createFriendRequestReturnsUnauthorizedWhenCurrentUserDoesNotExist() {
        when(userRepository.findByIdForUpdate(CURRENT_USER_ID))
            .thenReturn(Optional.empty());
        when(userRepository.findByIdForUpdate(RECEIVER_ID))
            .thenReturn(Optional.of(user(RECEIVER_ID, "Receiver User")));

        assertStatus(
            HttpStatus.UNAUTHORIZED,
            () -> friendshipService.createFriendRequest(
                CURRENT_USER_ID,
                new FriendshipCreateRequest(RECEIVER_ID)
            )
        );

        InOrder lockOrder = inOrder(userRepository);
        lockOrder.verify(userRepository).findByIdForUpdate(CURRENT_USER_ID);
        lockOrder.verify(userRepository).findByIdForUpdate(RECEIVER_ID);
        verify(friendshipRepository, never()).save(any(Friendship.class));
    }

    @Test
    void createFriendRequestStillLocksBothRowsAndReturnsUnauthorizedWhenBothUsersAreMissing() {
        Long currentUserId = 20L;
        Long receiverId = 5L;
        when(userRepository.findByIdForUpdate(receiverId))
            .thenReturn(Optional.empty());
        when(userRepository.findByIdForUpdate(currentUserId))
            .thenReturn(Optional.empty());

        assertStatus(
            HttpStatus.UNAUTHORIZED,
            () -> friendshipService.createFriendRequest(
                currentUserId,
                new FriendshipCreateRequest(receiverId)
            )
        );

        InOrder lockOrder = inOrder(userRepository);
        lockOrder.verify(userRepository).findByIdForUpdate(receiverId);
        lockOrder.verify(userRepository).findByIdForUpdate(currentUserId);
        verify(friendshipRepository, never())
            .findActiveBetweenForUpdate(any(), any(), any());
        verify(friendshipRepository, never()).save(any(Friendship.class));
    }

    @Test
    void createFriendRequestRejectsSameDirectionPendingDuplicate() {
        User currentUser = user(CURRENT_USER_ID, "Current User");
        User receiver = user(RECEIVER_ID, "Receiver User");
        Friendship existing = friendship(
            FRIENDSHIP_ID,
            currentUser,
            receiver,
            FriendshipStatus.PENDING,
            LocalDateTime.of(2026, 1, 2, 3, 4)
        );
        stubLockedUsers(currentUser, receiver);
        stubActiveRelationships(List.of(existing));

        assertStatus(
            HttpStatus.CONFLICT,
            () -> friendshipService.createFriendRequest(
                CURRENT_USER_ID,
                new FriendshipCreateRequest(RECEIVER_ID)
            )
        );

        verify(friendshipRepository, never()).save(any(Friendship.class));
        assertEquals(FriendshipStatus.PENDING, existing.getStatus());
    }

    @Test
    void createFriendRequestRejectsPendingRowThatDoesNotMatchSelectedPair() {
        User currentUser = user(CURRENT_USER_ID, "Current User");
        User receiver = user(RECEIVER_ID, "Receiver User");
        User unrelatedUser = user(30L, "Unrelated User");
        Friendship inconsistent = friendship(
            FRIENDSHIP_ID,
            currentUser,
            unrelatedUser,
            FriendshipStatus.PENDING,
            LocalDateTime.of(2026, 1, 2, 3, 4)
        );
        stubLockedUsers(currentUser, receiver);
        stubActiveRelationships(List.of(inconsistent));

        assertStatus(
            HttpStatus.CONFLICT,
            () -> friendshipService.createFriendRequest(
                CURRENT_USER_ID,
                new FriendshipCreateRequest(RECEIVER_ID)
            )
        );

        assertEquals(FriendshipStatus.PENDING, inconsistent.getStatus());
        verify(friendshipRepository, never()).save(any(Friendship.class));
    }

    @Test
    void createFriendRequestAcceptsReversePendingWithoutCreatingSecondRow() {
        User currentUser = user(CURRENT_USER_ID, "Current User");
        User receiver = user(RECEIVER_ID, "Receiver User");
        LocalDateTime originalCreatedAt = LocalDateTime.of(2026, 1, 2, 3, 4);
        Friendship existing = friendship(
            FRIENDSHIP_ID,
            receiver,
            currentUser,
            FriendshipStatus.PENDING,
            originalCreatedAt
        );
        stubLockedUsers(currentUser, receiver);
        stubActiveRelationships(List.of(existing));
        LocalDateTime beforeCall = LocalDateTime.now();

        FriendshipResponse response = friendshipService.createFriendRequest(
            CURRENT_USER_ID,
            new FriendshipCreateRequest(RECEIVER_ID)
        );

        LocalDateTime afterCall = LocalDateTime.now();
        assertAll(
            () -> assertEquals(FriendshipStatus.ACCEPTED, existing.getStatus()),
            () -> assertEquals(FRIENDSHIP_ID.toString(), response.id()),
            () -> assertSame(receiver, existing.getRequester()),
            () -> assertSame(currentUser, existing.getReceiver()),
            () -> assertEquals(RECEIVER_ID, response.requester().userId()),
            () -> assertEquals(CURRENT_USER_ID, response.receiver().userId()),
            () -> assertEquals(originalCreatedAt, existing.getCreatedAt()),
            () -> assertNotNull(existing.getStatusUpdateAt()),
            () -> assertFalse(existing.getStatusUpdateAt().isBefore(beforeCall)),
            () -> assertFalse(existing.getStatusUpdateAt().isAfter(afterCall))
        );
        verify(friendshipRepository, never()).save(
            argThat(candidate -> candidate != existing)
        );
    }

    @Test
    void createFriendRequestRejectsAcceptedFriendshipDuplicate() {
        User currentUser = user(CURRENT_USER_ID, "Current User");
        User receiver = user(RECEIVER_ID, "Receiver User");
        Friendship existing = friendship(
            FRIENDSHIP_ID,
            currentUser,
            receiver,
            FriendshipStatus.ACCEPTED,
            LocalDateTime.of(2026, 1, 2, 3, 4)
        );
        stubLockedUsers(currentUser, receiver);
        stubActiveRelationships(List.of(existing));

        assertStatus(
            HttpStatus.CONFLICT,
            () -> friendshipService.createFriendRequest(
                CURRENT_USER_ID,
                new FriendshipCreateRequest(RECEIVER_ID)
            )
        );

        verify(friendshipRepository, never()).save(any(Friendship.class));
    }

    @Test
    void createFriendRequestCreatesNewPendingWhenActiveQueryIgnoresRejectedHistory() {
        User currentUser = user(CURRENT_USER_ID, "Current User");
        User receiver = user(RECEIVER_ID, "Receiver User");
        stubLockedUsers(currentUser, receiver);
        stubActiveRelationships(List.of());
        assignIdOnSave(FRIENDSHIP_ID + 1);

        FriendshipResponse response = friendshipService.createFriendRequest(
            CURRENT_USER_ID,
            new FriendshipCreateRequest(RECEIVER_ID)
        );

        ArgumentCaptor<Friendship> savedCaptor = ArgumentCaptor.forClass(
            Friendship.class
        );
        verify(friendshipRepository).save(savedCaptor.capture());
        Friendship saved = savedCaptor.getValue();
        assertAll(
            () -> assertEquals(FRIENDSHIP_ID + 1, saved.getFriendshipId()),
            () -> assertEquals(FriendshipStatus.PENDING, saved.getStatus()),
            () -> assertSame(currentUser, saved.getRequester()),
            () -> assertSame(receiver, saved.getReceiver()),
            () -> assertEquals(FriendshipStatus.PENDING, response.status())
        );
    }

    @Test
    void createFriendRequestRejectsMultipleActiveRowsAsDataIntegrityConflict() {
        User currentUser = user(CURRENT_USER_ID, "Current User");
        User receiver = user(RECEIVER_ID, "Receiver User");
        Friendship first = friendship(
            FRIENDSHIP_ID,
            currentUser,
            receiver,
            FriendshipStatus.PENDING,
            LocalDateTime.of(2026, 1, 2, 3, 4)
        );
        Friendship second = friendship(
            FRIENDSHIP_ID + 1,
            receiver,
            currentUser,
            FriendshipStatus.ACCEPTED,
            LocalDateTime.of(2026, 1, 3, 3, 4)
        );
        stubLockedUsers(currentUser, receiver);
        stubActiveRelationships(List.of(first, second));

        assertStatus(
            HttpStatus.CONFLICT,
            () -> friendshipService.createFriendRequest(
                CURRENT_USER_ID,
                new FriendshipCreateRequest(RECEIVER_ID)
            )
        );

        verify(friendshipRepository, never()).save(any(Friendship.class));
    }

    @Test
    void createFriendRequestLocksCanonicalLowIdBeforeHighId() {
        Long currentUserId = 20L;
        Long receiverId = 5L;
        User currentUser = user(currentUserId, "Current User");
        User receiver = user(receiverId, "Receiver User");
        when(userRepository.findByIdForUpdate(receiverId))
            .thenReturn(Optional.of(receiver));
        when(userRepository.findByIdForUpdate(currentUserId))
            .thenReturn(Optional.of(currentUser));
        when(friendshipRepository.findActiveBetweenForUpdate(
                eq(receiverId),
                eq(currentUserId),
                activeStatuses()))
            .thenReturn(List.of());
        assignIdOnSave(FRIENDSHIP_ID);

        FriendshipResponse response = friendshipService.createFriendRequest(
            currentUserId,
            new FriendshipCreateRequest(receiverId)
        );

        InOrder lockOrder = inOrder(userRepository);
        lockOrder.verify(userRepository).findByIdForUpdate(receiverId);
        lockOrder.verify(userRepository).findByIdForUpdate(currentUserId);
        assertAll(
            () -> assertEquals(currentUserId, response.requester().userId()),
            () -> assertEquals(receiverId, response.receiver().userId())
        );
    }

    @Test
    void respondToFriendRequestAcceptsPendingRequestForReceiver() {
        User requester = user(CURRENT_USER_ID, "Requester");
        User receiver = user(RECEIVER_ID, "Receiver");
        Friendship pending = friendship(
            FRIENDSHIP_ID,
            requester,
            receiver,
            FriendshipStatus.PENDING,
            LocalDateTime.of(2026, 1, 2, 3, 4)
        );
        stubCurrentUser(receiver);
        when(friendshipRepository.findByIdForUpdate(FRIENDSHIP_ID))
            .thenReturn(Optional.of(pending));
        LocalDateTime beforeCall = LocalDateTime.now();

        FriendshipResponse response = friendshipService.respondToFriendRequest(
            RECEIVER_ID,
            FRIENDSHIP_ID,
            new FriendshipDecisionRequest(FriendshipStatus.ACCEPTED)
        );

        LocalDateTime afterCall = LocalDateTime.now();
        assertFinalDecision(
            pending,
            response,
            FriendshipStatus.ACCEPTED,
            beforeCall,
            afterCall
        );
        assertAll(
            () -> assertSame(requester, pending.getRequester()),
            () -> assertSame(receiver, pending.getReceiver()),
            () -> assertEquals(
                LocalDateTime.of(2026, 1, 2, 3, 4),
                pending.getCreatedAt()
            )
        );
    }

    @Test
    void respondToFriendRequestRejectsPendingRequestForReceiver() {
        User requester = user(CURRENT_USER_ID, "Requester");
        User receiver = user(RECEIVER_ID, "Receiver");
        Friendship pending = friendship(
            FRIENDSHIP_ID,
            requester,
            receiver,
            FriendshipStatus.PENDING,
            LocalDateTime.of(2026, 1, 2, 3, 4)
        );
        stubCurrentUser(receiver);
        when(friendshipRepository.findByIdForUpdate(FRIENDSHIP_ID))
            .thenReturn(Optional.of(pending));
        LocalDateTime beforeCall = LocalDateTime.now();

        FriendshipResponse response = friendshipService.respondToFriendRequest(
            RECEIVER_ID,
            FRIENDSHIP_ID,
            new FriendshipDecisionRequest(FriendshipStatus.REJECTED)
        );

        LocalDateTime afterCall = LocalDateTime.now();
        assertFinalDecision(
            pending,
            response,
            FriendshipStatus.REJECTED,
            beforeCall,
            afterCall
        );
        assertAll(
            () -> assertSame(requester, pending.getRequester()),
            () -> assertSame(receiver, pending.getReceiver()),
            () -> assertEquals(
                LocalDateTime.of(2026, 1, 2, 3, 4),
                pending.getCreatedAt()
            )
        );
    }

    @Test
    void respondToFriendRequestForbidsRequester() {
        User requester = user(CURRENT_USER_ID, "Requester");
        User receiver = user(RECEIVER_ID, "Receiver");
        Friendship pending = friendship(
            FRIENDSHIP_ID,
            requester,
            receiver,
            FriendshipStatus.PENDING,
            LocalDateTime.of(2026, 1, 2, 3, 4)
        );
        stubCurrentUser(requester);
        when(friendshipRepository.findByIdForUpdate(FRIENDSHIP_ID))
            .thenReturn(Optional.of(pending));

        assertStatus(
            HttpStatus.FORBIDDEN,
            () -> friendshipService.respondToFriendRequest(
                CURRENT_USER_ID,
                FRIENDSHIP_ID,
                new FriendshipDecisionRequest(FriendshipStatus.ACCEPTED)
            )
        );

        assertEquals(FriendshipStatus.PENDING, pending.getStatus());
    }

    @Test
    void respondToFriendRequestChecksAuthorizationBeforeFinalStatus() {
        User requester = user(CURRENT_USER_ID, "Requester");
        User receiver = user(RECEIVER_ID, "Receiver");
        Friendship accepted = friendship(
            FRIENDSHIP_ID,
            requester,
            receiver,
            FriendshipStatus.ACCEPTED,
            LocalDateTime.of(2026, 1, 2, 3, 4)
        );
        stubCurrentUser(requester);
        when(friendshipRepository.findByIdForUpdate(FRIENDSHIP_ID))
            .thenReturn(Optional.of(accepted));

        assertStatus(
            HttpStatus.FORBIDDEN,
            () -> friendshipService.respondToFriendRequest(
                CURRENT_USER_ID,
                FRIENDSHIP_ID,
                new FriendshipDecisionRequest(FriendshipStatus.REJECTED)
            )
        );

        assertEquals(FriendshipStatus.ACCEPTED, accepted.getStatus());
    }

    @Test
    void respondToFriendRequestForbidsUnrelatedUser() {
        Long unrelatedUserId = 30L;
        User requester = user(CURRENT_USER_ID, "Requester");
        User receiver = user(RECEIVER_ID, "Receiver");
        User unrelated = user(unrelatedUserId, "Unrelated");
        Friendship pending = friendship(
            FRIENDSHIP_ID,
            requester,
            receiver,
            FriendshipStatus.PENDING,
            LocalDateTime.of(2026, 1, 2, 3, 4)
        );
        stubCurrentUser(unrelated);
        when(friendshipRepository.findByIdForUpdate(FRIENDSHIP_ID))
            .thenReturn(Optional.of(pending));

        assertStatus(
            HttpStatus.FORBIDDEN,
            () -> friendshipService.respondToFriendRequest(
                unrelatedUserId,
                FRIENDSHIP_ID,
                new FriendshipDecisionRequest(FriendshipStatus.REJECTED)
            )
        );

        assertEquals(FriendshipStatus.PENDING, pending.getStatus());
    }

    @Test
    void respondToFriendRequestRejectsPendingAsDecision() {
        assertStatus(
            HttpStatus.BAD_REQUEST,
            () -> friendshipService.respondToFriendRequest(
                RECEIVER_ID,
                FRIENDSHIP_ID,
                new FriendshipDecisionRequest(FriendshipStatus.PENDING)
            )
        );

        verifyNoInteractions(userRepository, friendshipRepository);
    }

    @Test
    void respondToFriendRequestRejectsAlreadyAcceptedFriendship() {
        User requester = user(CURRENT_USER_ID, "Requester");
        User receiver = user(RECEIVER_ID, "Receiver");
        Friendship accepted = friendship(
            FRIENDSHIP_ID,
            requester,
            receiver,
            FriendshipStatus.ACCEPTED,
            LocalDateTime.of(2026, 1, 2, 3, 4)
        );
        stubCurrentUser(receiver);
        when(friendshipRepository.findByIdForUpdate(FRIENDSHIP_ID))
            .thenReturn(Optional.of(accepted));

        assertStatus(
            HttpStatus.CONFLICT,
            () -> friendshipService.respondToFriendRequest(
                RECEIVER_ID,
                FRIENDSHIP_ID,
                new FriendshipDecisionRequest(FriendshipStatus.REJECTED)
            )
        );

        assertEquals(FriendshipStatus.ACCEPTED, accepted.getStatus());
    }

    @Test
    void respondToFriendRequestRejectsAlreadyRejectedFriendship() {
        User requester = user(CURRENT_USER_ID, "Requester");
        User receiver = user(RECEIVER_ID, "Receiver");
        Friendship rejected = friendship(
            FRIENDSHIP_ID,
            requester,
            receiver,
            FriendshipStatus.REJECTED,
            LocalDateTime.of(2026, 1, 2, 3, 4)
        );
        stubCurrentUser(receiver);
        when(friendshipRepository.findByIdForUpdate(FRIENDSHIP_ID))
            .thenReturn(Optional.of(rejected));

        assertStatus(
            HttpStatus.CONFLICT,
            () -> friendshipService.respondToFriendRequest(
                RECEIVER_ID,
                FRIENDSHIP_ID,
                new FriendshipDecisionRequest(FriendshipStatus.ACCEPTED)
            )
        );

        assertEquals(FriendshipStatus.REJECTED, rejected.getStatus());
    }

    @Test
    void respondToFriendRequestReturnsNotFoundForMissingFriendship() {
        User receiver = user(RECEIVER_ID, "Receiver");
        stubCurrentUser(receiver);
        when(friendshipRepository.findByIdForUpdate(FRIENDSHIP_ID))
            .thenReturn(Optional.empty());

        assertStatus(
            HttpStatus.NOT_FOUND,
            () -> friendshipService.respondToFriendRequest(
                RECEIVER_ID,
                FRIENDSHIP_ID,
                new FriendshipDecisionRequest(FriendshipStatus.ACCEPTED)
            )
        );
    }

    @Test
    void respondToFriendRequestReturnsUnauthorizedWhenCurrentUserNoLongerExists() {
        when(userRepository.findById(RECEIVER_ID))
            .thenReturn(Optional.empty());

        assertStatus(
            HttpStatus.UNAUTHORIZED,
            () -> friendshipService.respondToFriendRequest(
                RECEIVER_ID,
                FRIENDSHIP_ID,
                new FriendshipDecisionRequest(FriendshipStatus.ACCEPTED)
            )
        );

        verify(friendshipRepository, never()).findByIdForUpdate(any());
    }

    @Test
    void getFriendshipsUsesOnlyVisibleStatusesAndMapsResponses() {
        User currentUser = user(CURRENT_USER_ID, "Current User");
        User firstFriend = user(RECEIVER_ID, "First Friend");
        User secondFriend = user(30L, "Second Friend");
        Friendship pending = friendship(
            FRIENDSHIP_ID,
            currentUser,
            firstFriend,
            FriendshipStatus.PENDING,
            LocalDateTime.of(2026, 1, 3, 3, 4)
        );
        Friendship accepted = friendship(
            FRIENDSHIP_ID + 1,
            secondFriend,
            currentUser,
            FriendshipStatus.ACCEPTED,
            LocalDateTime.of(2026, 1, 2, 3, 4)
        );
        stubCurrentUser(currentUser);
        when(friendshipRepository.findVisibleByUserId(
                eq(CURRENT_USER_ID),
                activeStatuses()))
            .thenReturn(List.of(pending, accepted));

        List<FriendshipResponse> responses = friendshipService
            .getFriendships(CURRENT_USER_ID);

        verify(friendshipRepository).findVisibleByUserId(
            eq(CURRENT_USER_ID),
            argThat(statuses ->
                statuses.size() == 2
                && statuses.contains(FriendshipStatus.PENDING)
                && statuses.contains(FriendshipStatus.ACCEPTED)
                && !statuses.contains(FriendshipStatus.REJECTED)
            )
        );
        assertAll(
            () -> assertEquals(2, responses.size()),
            () -> assertEquals(FRIENDSHIP_ID.toString(), responses.get(0).id()),
            () -> assertEquals(
                FriendshipStatus.PENDING,
                responses.get(0).status()
            ),
            () -> assertEquals(CURRENT_USER_ID, responses.get(0).requester().userId()),
            () -> assertEquals(RECEIVER_ID, responses.get(0).receiver().userId()),
            () -> assertEquals(
                (FRIENDSHIP_ID + 1) + "",
                responses.get(1).id()
            ),
            () -> assertEquals(
                FriendshipStatus.ACCEPTED,
                responses.get(1).status()
            ),
            () -> assertEquals(30L, responses.get(1).requester().userId()),
            () -> assertEquals(CURRENT_USER_ID, responses.get(1).receiver().userId())
        );
    }

    @Test
    void getFriendshipsReturnsUnauthorizedWhenCurrentUserNoLongerExists() {
        when(userRepository.findById(CURRENT_USER_ID))
            .thenReturn(Optional.empty());

        assertStatus(
            HttpStatus.UNAUTHORIZED,
            () -> friendshipService.getFriendships(CURRENT_USER_ID)
        );

        verify(friendshipRepository, never())
            .findVisibleByUserId(any(), any());
    }

    @Test
    void getFriendActivityReadsOnlyAcceptedFriendsLogs() {
        User currentUser = user(CURRENT_USER_ID, "Current User");
        User friend = user(RECEIVER_ID, "Friend");
        Friendship accepted = friendship(
            FRIENDSHIP_ID,
            friend,
            currentUser,
            FriendshipStatus.ACCEPTED,
            LocalDateTime.of(2026, 1, 2, 3, 4)
        );
        ActivityReference running = new ActivityReference();
        running.setActivityName("running");
        running.setDetail1Unit("minutes");
        ActivityLog log = new ActivityLog();
        log.setId(7L);
        log.setUser(friend);
        log.setActivityReference(running);
        log.setDetail1Value(30.0);
        stubCurrentUser(currentUser);
        when(friendshipRepository.findVisibleByUserId(
                CURRENT_USER_ID, List.of(FriendshipStatus.ACCEPTED)))
            .thenReturn(List.of(accepted));
        when(activityLogRepository.findRecentByUserIds(
                eq(List.of(RECEIVER_ID)), any(), any()))
            .thenReturn(List.of(log));

        List<FriendActivityResponse> feed = friendshipService
            .getFriendActivity(CURRENT_USER_ID);

        assertEquals(1, feed.size());
        assertEquals(RECEIVER_ID, feed.get(0).friend().userId());
        assertEquals("running", feed.get(0).activityName());
        assertEquals(30.0, feed.get(0).detail1Value());
    }

    @Test
    void getFriendActivityWithoutFriendsSkipsTheLogQuery() {
        stubCurrentUser(user(CURRENT_USER_ID, "Current User"));
        when(friendshipRepository.findVisibleByUserId(
                CURRENT_USER_ID, List.of(FriendshipStatus.ACCEPTED)))
            .thenReturn(List.of());

        assertTrue(friendshipService.getFriendActivity(CURRENT_USER_ID).isEmpty());
        verifyNoInteractions(activityLogRepository);
    }

    private void stubLockedUsers(User currentUser, User receiver) {
        when(userRepository.findByIdForUpdate(currentUser.getId()))
            .thenReturn(Optional.of(currentUser));
        when(userRepository.findByIdForUpdate(receiver.getId()))
            .thenReturn(Optional.of(receiver));
    }

    private void stubCurrentUser(User currentUser) {
        when(userRepository.findById(currentUser.getId()))
            .thenReturn(Optional.of(currentUser));
    }

    private void stubActiveRelationships(List<Friendship> relationships) {
        when(friendshipRepository.findActiveBetweenForUpdate(
                eq(CURRENT_USER_ID),
                eq(RECEIVER_ID),
                activeStatuses()))
            .thenReturn(relationships);
    }

    private void assignIdOnSave(Long friendshipId) {
        when(friendshipRepository.save(any(Friendship.class)))
            .thenAnswer(invocation -> {
                Friendship friendship = invocation.getArgument(
                    0,
                    Friendship.class
                );
                friendship.setFriendshipId(friendshipId);
                return friendship;
            });
    }

    private static List<FriendshipStatus> activeStatuses() {
        return eq(List.of(
            FriendshipStatus.PENDING,
            FriendshipStatus.ACCEPTED
        ));
    }

    private static User user(Long id, String name) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        return user;
    }

    private static Friendship friendship(
            Long id,
            User requester,
            User receiver,
            FriendshipStatus status,
            LocalDateTime createdAt) {
        Friendship friendship = new Friendship();
        friendship.setFriendshipId(id);
        friendship.setRequester(requester);
        friendship.setReceiver(receiver);
        friendship.setStatus(status);
        friendship.setCreatedAt(createdAt);
        return friendship;
    }

    private static void assertFinalDecision(
            Friendship friendship,
            FriendshipResponse response,
            FriendshipStatus expectedStatus,
            LocalDateTime beforeCall,
            LocalDateTime afterCall) {
        assertAll(
            () -> assertEquals(expectedStatus, friendship.getStatus()),
            () -> assertEquals(expectedStatus, response.status()),
            () -> assertEquals(
                friendship.getFriendshipId().toString(),
                response.id()
            ),
            () -> assertNotNull(friendship.getStatusUpdateAt()),
            () -> assertFalse(
                friendship.getStatusUpdateAt().isBefore(beforeCall)
            ),
            () -> assertFalse(
                friendship.getStatusUpdateAt().isAfter(afterCall)
            )
        );
    }

    private static ResponseStatusException assertStatus(
            HttpStatus expected,
            Executable executable) {
        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            executable
        );
        assertEquals(expected, exception.getStatusCode());
        return exception;
    }
}
