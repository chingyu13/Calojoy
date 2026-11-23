package com.caljoy.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.dto.FriendActivityResponse;
import com.caljoy.dto.FriendshipCreateRequest;
import com.caljoy.dto.FriendshipDecisionRequest;
import com.caljoy.dto.FriendshipResponse;
import com.caljoy.model.Friendship;
import com.caljoy.model.User;
import com.caljoy.model.enums.FriendshipStatus;
import com.caljoy.repository.ActivityLogRepository;
import com.caljoy.repository.FriendshipRepository;
import com.caljoy.repository.UserRepository;

@Service
public class FriendshipService {

    // Rejected rows remain as history; only pending and accepted rows are visible.
    private static final List<FriendshipStatus> ACTIVE_STATUSES = List.of(
        FriendshipStatus.PENDING,
        FriendshipStatus.ACCEPTED
    );

    // How far back and how many items the friends' activity feed shows
    private static final int FRIEND_ACTIVITY_DAYS = 7;
    private static final int FRIEND_ACTIVITY_LIMIT = 30;

    private final FriendshipRepository friendshipRepository;
    private final UserRepository userRepository;
    private final ActivityLogRepository activityLogRepository;

    public FriendshipService(
            FriendshipRepository friendshipRepository,
            UserRepository userRepository,
            ActivityLogRepository activityLogRepository) {
        this.friendshipRepository = friendshipRepository;
        this.userRepository = userRepository;
        this.activityLogRepository = activityLogRepository;
    }

    @Transactional(readOnly = true)
    public List<FriendshipResponse> getFriendships(Long currentUserId) {
        requireCurrentUser(currentUserId);

        return friendshipRepository
            .findVisibleByUserId(currentUserId, ACTIVE_STATUSES)
            .stream()
            .map(FriendshipResponse::from)
            .toList();
    }

    // Recent activities logged by accepted friends only, newest first
    @Transactional(readOnly = true)
    public List<FriendActivityResponse> getFriendActivity(Long currentUserId) {
        requireCurrentUser(currentUserId);

        List<Long> friendIds = friendshipRepository
            .findVisibleByUserId(currentUserId, List.of(FriendshipStatus.ACCEPTED))
            .stream()
            .map(f -> f.getRequester().getId().equals(currentUserId)
                ? f.getReceiver().getId()
                : f.getRequester().getId())
            .toList();

        if (friendIds.isEmpty()) {
            return List.of();
        }

        return activityLogRepository
            .findRecentByUserIds(
                friendIds,
                LocalDateTime.now().minusDays(FRIEND_ACTIVITY_DAYS),
                PageRequest.of(0, FRIEND_ACTIVITY_LIMIT)
            )
            .stream()
            .map(FriendActivityResponse::from)
            .toList();
    }

    @Transactional
    public FriendshipResponse createFriendRequest(
            Long currentUserId,
            FriendshipCreateRequest request) {
        if (currentUserId == null) {
            throw unauthorized();
        }

        Long receiverId = requireReceiverId(request);
        if (currentUserId.equals(receiverId)) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "You cannot send a friend request to yourself."
            );
        }

        // Canonical lock order serializes concurrent A-to-B and B-to-A requests.
        long lowId = Math.min(currentUserId, receiverId);
        long highId = Math.max(currentUserId, receiverId);

        Optional<User> lowUser = userRepository.findByIdForUpdate(lowId);
        Optional<User> highUser = userRepository.findByIdForUpdate(highId);

        Optional<User> requesterResult = currentUserId.equals(lowId)
            ? lowUser
            : highUser;
        Optional<User> receiverResult = receiverId.equals(lowId)
            ? lowUser
            : highUser;

        User requester = requesterResult.orElseThrow(this::unauthorized);
        User receiver = receiverResult.orElseThrow(() ->
            new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "The selected user does not exist."
            )
        );

        // An active relationship is unique for the unordered pair, in either direction.
        List<Friendship> activeRelationships = friendshipRepository
            .findActiveBetweenForUpdate(lowId, highId, ACTIVE_STATUSES);

        if (activeRelationships.size() > 1) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Multiple active friendship records exist for this pair."
            );
        }

        if (activeRelationships.isEmpty()) {
            Friendship friendship = new Friendship();
            friendship.setRequester(requester);
            friendship.setReceiver(receiver);
            friendship.setStatus(FriendshipStatus.PENDING);
            friendship.setStatusUpdateAt(null);

            return FriendshipResponse.from(friendshipRepository.save(friendship));
        }

        Friendship existing = activeRelationships.get(0);
        if (existing.getStatus() == FriendshipStatus.ACCEPTED) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "You are already friends with this user."
            );
        }

        if (existing.getStatus() != FriendshipStatus.PENDING) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "The active friendship record has an invalid status."
            );
        }

        boolean sameDirection =
            currentUserId.equals(existing.getRequester().getId())
            && receiverId.equals(existing.getReceiver().getId());
        if (sameDirection) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "A friend request is already pending."
            );
        }

        boolean reverseDirection =
            receiverId.equals(existing.getRequester().getId())
            && currentUserId.equals(existing.getReceiver().getId());
        if (!reverseDirection) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "The active friendship record does not match this pair."
            );
        }

        // A reverse pending request accepts the existing row instead of duplicating it.
        existing.setStatus(FriendshipStatus.ACCEPTED);
        existing.setStatusUpdateAt(LocalDateTime.now());
        return FriendshipResponse.from(existing);
    }

    @Transactional
    public FriendshipResponse respondToFriendRequest(
            Long currentUserId,
            Long friendshipId,
            FriendshipDecisionRequest request) {
        FriendshipStatus decision = request == null ? null : request.status();
        if (decision != FriendshipStatus.ACCEPTED
                && decision != FriendshipStatus.REJECTED) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Friend requests can only be accepted or rejected."
            );
        }

        if (friendshipId == null || friendshipId <= 0) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Friendship ID must be positive."
            );
        }

        requireCurrentUser(currentUserId);

        Friendship friendship = friendshipRepository
            .findByIdForUpdate(friendshipId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Friend request not found."
            ));

        if (!currentUserId.equals(friendship.getReceiver().getId())) {
            throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Only the receiver can respond to this friend request."
            );
        }

        if (friendship.getStatus() != FriendshipStatus.PENDING) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "This friend request has already been resolved."
            );
        }

        friendship.setStatus(decision);
        friendship.setStatusUpdateAt(LocalDateTime.now());
        return FriendshipResponse.from(friendship);
    }

    private User requireCurrentUser(Long currentUserId) {
        if (currentUserId == null) {
            throw unauthorized();
        }

        return userRepository.findById(currentUserId)
            .orElseThrow(this::unauthorized);
    }

    private Long requireReceiverId(FriendshipCreateRequest request) {
        if (request == null
                || request.receiverId() == null
                || request.receiverId() <= 0) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Receiver ID must be positive."
            );
        }
        return request.receiverId();
    }

    private ResponseStatusException unauthorized() {
        return new ResponseStatusException(
            HttpStatus.UNAUTHORIZED,
            "Please sign in again to continue."
        );
    }
}
