package com.caljoy.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.dto.InvitationCreateRequest;
import com.caljoy.dto.InvitationReplyRequest;
import com.caljoy.dto.InvitationResponse;
import com.caljoy.model.ActivityLog;
import com.caljoy.model.Invitation;
import com.caljoy.model.InvitationPhoto;
import com.caljoy.model.User;
import com.caljoy.model.enums.FriendshipStatus;
import com.caljoy.model.enums.InvitationStatus;
import com.caljoy.model.enums.InvitationType;
import com.caljoy.repository.ActivityLogRepository;
import com.caljoy.repository.FriendshipRepository;
import com.caljoy.repository.InvitationPhotoRepository;
import com.caljoy.repository.InvitationRepository;
import com.caljoy.repository.UserRepository;

@Service
public class InvitationService {

    // Plans can be for today or up to three days ahead (Sydney time)
    private static final ZoneId ZONE = ZoneId.of("Australia/Sydney");
    private static final int MAX_DAYS_AHEAD = 3;

    // Photos are kept as long as the notifications feed shows them
    static final int PHOTO_DAYS = 7;
    private static final int MAX_PHOTO_BYTES = 1_048_576;
    // Served back as-is, so no SVG or other active content
    private static final List<String> PHOTO_TYPES = List.of("image/jpeg", "image/png", "image/webp");

    // Invites stay listed while they can still be acted on or shown in the feed
    private static final int LIST_DAYS = PHOTO_DAYS + MAX_DAYS_AHEAD;

    private static final int MAX_TITLE_LENGTH = 40;
    private static final int MAX_NOTE_WORDS = 30;
    private static final int MAX_NOTE_LENGTH = 150;

    private final InvitationRepository invitationRepository;
    private final InvitationPhotoRepository photoRepository;
    private final FriendshipRepository friendshipRepository;
    private final UserRepository userRepository;
    private final ActivityLogRepository activityLogRepository;

    public InvitationService(
            InvitationRepository invitationRepository,
            InvitationPhotoRepository photoRepository,
            FriendshipRepository friendshipRepository,
            UserRepository userRepository,
            ActivityLogRepository activityLogRepository) {
        this.invitationRepository = invitationRepository;
        this.photoRepository = photoRepository;
        this.friendshipRepository = friendshipRepository;
        this.userRepository = userRepository;
        this.activityLogRepository = activityLogRepository;
    }

    @Transactional(readOnly = true)
    public List<InvitationResponse> getInvitations(Long currentUserId) {
        requireCurrentUser(currentUserId);

        return invitationRepository
            .findRecentByUserId(currentUserId, LocalDateTime.now().minusDays(LIST_DAYS))
            .stream()
            .map(InvitationResponse::from)
            .toList();
    }

    @Transactional
    public InvitationResponse createInvitation(
            Long currentUserId,
            InvitationCreateRequest request) {
        User requester = requireCurrentUser(currentUserId);
        if (request == null || request.receiverId() == null || request.type() == null) {
            throw badRequest("Pick a friend and what to do together.");
        }
        if (currentUserId.equals(request.receiverId())) {
            throw badRequest("You cannot invite yourself.");
        }

        User receiver = userRepository.findById(request.receiverId())
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "The selected user does not exist."
            ));

        boolean friends = !friendshipRepository.findAcceptedBetweenUsers(
            List.of(currentUserId, receiver.getId()),
            FriendshipStatus.ACCEPTED
        ).isEmpty();
        if (!friends) {
            throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "You can only invite friends."
            );
        }

        String title = request.title() == null ? "" : request.title().strip();
        if (title.isEmpty() || title.length() > MAX_TITLE_LENGTH) {
            throw badRequest("Say what to do in 1 to " + MAX_TITLE_LENGTH + " characters.");
        }

        LocalDate today = LocalDate.now(ZONE);
        LocalDate planDate = request.planDate();
        if (planDate == null
                || planDate.isBefore(today)
                || planDate.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw badRequest("Pick today or one of the next " + MAX_DAYS_AHEAD + " days.");
        }

        Invitation invitation = new Invitation();
        invitation.setRequester(requester);
        invitation.setReceiver(receiver);
        invitation.setType(request.type());
        invitation.setTitle(title);
        invitation.setPlanDate(planDate);
        invitation.setStatus(InvitationStatus.INVITED);
        invitation.setInviteNote(cleanNote(request.note()));

        return InvitationResponse.from(invitationRepository.save(invitation));
    }

    @Transactional
    public InvitationResponse replyToInvitation(
            Long currentUserId,
            Long invitationId,
            InvitationReplyRequest request) {
        InvitationStatus decision = request == null ? null : request.status();
        if (decision != InvitationStatus.ACCEPTED
                && decision != InvitationStatus.REJECTED) {
            throw badRequest("Invitations can only be accepted or rejected.");
        }
        requireCurrentUser(currentUserId);

        Invitation invitation = requireInvitation(invitationId);
        if (!currentUserId.equals(invitation.getReceiver().getId())) {
            throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Only the invited friend can reply."
            );
        }
        if (invitation.getStatus() != InvitationStatus.INVITED) {
            throw conflict("This invitation has already been answered.");
        }
        if (invitation.getPlanDate().isBefore(LocalDate.now(ZONE))) {
            throw conflict("This invitation has expired.");
        }

        invitation.setStatus(decision);
        invitation.setReplyNote(cleanNote(request.note()));
        invitation.setRepliedAt(LocalDateTime.now());
        return InvitationResponse.from(invitation);
    }

    // Either person can complete an accepted invite; the first one counts.
    @Transactional
    public InvitationResponse completeInvitation(
            Long currentUserId,
            Long invitationId,
            String note,
            Long activityLogId,
            byte[] photo,
            String photoContentType) {
        User currentUser = requireCurrentUser(currentUserId);

        Invitation invitation = requireInvitation(invitationId);
        requireParticipant(invitation, currentUserId);
        if (invitation.getStatus() != InvitationStatus.ACCEPTED) {
            throw conflict(invitation.getStatus() == InvitationStatus.COMPLETED
                ? "This invitation is already completed."
                : "Only accepted invitations can be completed.");
        }

        if (activityLogId != null) {
            if (invitation.getType() != InvitationType.ACTIVITY) {
                throw badRequest("Only activity invitations can link an activity log.");
            }
            invitation.setActivityLog(requireOwnActivityLog(currentUserId, activityLogId));
        }

        boolean hasPhoto = photo != null && photo.length > 0;
        if (hasPhoto) {
            if (photo.length > MAX_PHOTO_BYTES) {
                throw badRequest("That photo is too large. Please use one under 1 MB.");
            }
            if (photoContentType == null || !PHOTO_TYPES.contains(photoContentType)) {
                throw badRequest("Only JPEG, PNG or WebP photos can be attached.");
            }
            InvitationPhoto stored = new InvitationPhoto();
            stored.setInvitationId(invitation.getId());
            stored.setContentType(photoContentType);
            stored.setData(photo);
            photoRepository.save(stored);
        }

        invitation.setStatus(InvitationStatus.COMPLETED);
        invitation.setCompletedBy(currentUser);
        invitation.setCompleteNote(cleanNote(note));
        invitation.setHasPhoto(hasPhoto);
        invitation.setCompletedAt(LocalDateTime.now());
        return InvitationResponse.from(invitation);
    }

    @Transactional(readOnly = true)
    public InvitationPhoto getPhoto(Long currentUserId, Long invitationId) {
        requireCurrentUser(currentUserId);

        Invitation invitation = invitationRepository.findById(invitationId)
            .orElseThrow(this::photoNotFound);
        requireParticipant(invitation, currentUserId);
        return photoRepository.findById(invitationId)
            .orElseThrow(this::photoNotFound);
    }

    // Run daily by InvitationScheduler
    @Transactional
    public int deleteExpiredPhotos() {
        List<Long> ids = invitationRepository.findIdsWithPhotoCompletedBefore(
            LocalDateTime.now().minusDays(PHOTO_DAYS)
        );
        if (ids.isEmpty()) {
            return 0;
        }
        photoRepository.deleteByInvitationIds(ids);
        invitationRepository.clearPhotoFlags(ids);
        return ids.size();
    }

    // Blank notes are dropped; otherwise at most 30 words and 150 characters
    static String cleanNote(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        String cleaned = note.strip();
        if (cleaned.split("\\s+").length > MAX_NOTE_WORDS
                || cleaned.length() > MAX_NOTE_LENGTH) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Keep the message under " + MAX_NOTE_WORDS + " words."
            );
        }
        return cleaned;
    }

    private ActivityLog requireOwnActivityLog(Long currentUserId, Long activityLogId) {
        Optional<ActivityLog> log = activityLogRepository.findById(activityLogId);
        if (log.isEmpty()
                || log.get().getDeletedAt() != null
                || !currentUserId.equals(log.get().getUser().getId())) {
            throw badRequest("Pick one of your own activity logs.");
        }
        return log.get();
    }

    private Invitation requireInvitation(Long invitationId) {
        if (invitationId == null || invitationId <= 0) {
            throw badRequest("Invitation ID must be positive.");
        }
        return invitationRepository.findByIdForUpdate(invitationId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Invitation not found."
            ));
    }

    private void requireParticipant(Invitation invitation, Long currentUserId) {
        if (!currentUserId.equals(invitation.getRequester().getId())
                && !currentUserId.equals(invitation.getReceiver().getId())) {
            throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "This invitation is not yours."
            );
        }
    }

    private User requireCurrentUser(Long currentUserId) {
        if (currentUserId == null) {
            throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Please sign in again to continue."
            );
        }
        return userRepository.findById(currentUserId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Please sign in again to continue."
            ));
    }

    private ResponseStatusException photoNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found.");
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
