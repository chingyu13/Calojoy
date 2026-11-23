package com.caljoy.integration.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.dto.InvitationCreateRequest;
import com.caljoy.dto.InvitationReplyRequest;
import com.caljoy.dto.InvitationResponse;
import com.caljoy.model.ActivityLog;
import com.caljoy.model.ActivityReference;
import com.caljoy.model.Friendship;
import com.caljoy.model.Invitation;
import com.caljoy.model.User;
import com.caljoy.model.enums.FriendshipStatus;
import com.caljoy.model.enums.InvitationStatus;
import com.caljoy.model.enums.InvitationType;
import com.caljoy.repository.ActivityLogRepository;
import com.caljoy.repository.ActivityReferenceRepository;
import com.caljoy.repository.FriendshipRepository;
import com.caljoy.repository.InvitationPhotoRepository;
import com.caljoy.repository.InvitationRepository;
import com.caljoy.repository.UserRepository;
import com.caljoy.service.InvitationService;

@DataJpaTest
@Import(InvitationService.class)
class InvitationIntegrationTest {
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2, 3};

    @Autowired InvitationService invitations;
    @Autowired InvitationRepository invitationRepository;
    @Autowired InvitationPhotoRepository photoRepository;
    @Autowired UserRepository users;
    @Autowired FriendshipRepository friendships;
    @Autowired ActivityReferenceRepository references;
    @Autowired ActivityLogRepository activityLogs;
    @Autowired TestEntityManager entityManager;

    private User kelvin;
    private User winston;
    private User stranger;
    private LocalDate today;

    @BeforeEach void setUp() {
        kelvin = user("inv-kelvin", "Kelvin");
        winston = user("inv-winston", "Winston");
        stranger = user("inv-stranger", "Stranger");
        friends(kelvin, winston);
        today = LocalDate.now(ZoneId.of("Australia/Sydney"));
    }

    @Test void foodInviteGoesFromInviteToAcceptToCompleteWithAllThreeNotes() {
        InvitationResponse sent = invitations.createInvitation(kelvin.getId(),
            new InvitationCreateRequest(winston.getId(), InvitationType.FOOD, "  beef noodles ", today, "I'm paying!"));
        assertEquals(InvitationStatus.INVITED, sent.status());
        assertEquals("beef noodles", sent.title());
        assertEquals("I'm paying!", sent.notes().invite());

        InvitationResponse accepted = invitations.replyToInvitation(winston.getId(), sent.id(),
            new InvitationReplyRequest(InvitationStatus.ACCEPTED, "yes I'll go to the store on George St"));
        assertEquals(InvitationStatus.ACCEPTED, accepted.status());
        assertEquals("yes I'll go to the store on George St", accepted.notes().reply());
        assertNotNull(accepted.repliedAt());

        InvitationResponse done = invitations.completeInvitation(winston.getId(), sent.id(),
            "so good", null, JPEG, "image/jpeg");
        assertEquals(InvitationStatus.COMPLETED, done.status());
        assertEquals(winston.getId(), done.completedBy());
        assertEquals("so good", done.notes().complete());
        assertTrue(done.hasPhoto());
        assertArrayEquals(JPEG, invitations.getPhoto(kelvin.getId(), sent.id()).getData());
        assertEquals("image/jpeg", invitations.getPhoto(winston.getId(), sent.id()).getContentType());

        // Both sides see it
        assertEquals(List.of(sent.id()), ids(invitations.getInvitations(kelvin.getId())));
        assertEquals(List.of(sent.id()), ids(invitations.getInvitations(winston.getId())));
        assertTrue(invitations.getInvitations(stranger.getId()).isEmpty());
    }

    @Test void activityInviteCanLinkTheCompletersOwnLog() {
        Long id = invite(InvitationType.ACTIVITY, "jogging", today.plusDays(1));
        invitations.replyToInvitation(winston.getId(), id, new InvitationReplyRequest(InvitationStatus.ACCEPTED, "  "));
        ActivityLog run = activityLog(kelvin, null);

        InvitationResponse done = invitations.completeInvitation(kelvin.getId(), id, null, run.getId(), null, null);

        assertEquals(kelvin.getId(), done.completedBy());
        assertNull(done.notes().reply());
        assertFalse(done.hasPhoto());
        assertEquals("Running", done.activity().activityName());
        assertEquals(5.0, done.activity().detail1Value());
        assertEquals("km", done.activity().detail1Unit());
        assertEquals(30.0, done.activity().detail2Value());
        assertEquals("minutes", done.activity().detail2Unit());
        assertEquals(404, status(() -> invitations.getPhoto(kelvin.getId(), id)));
    }

    @Test void rejectKeepsTheReplyNoteAndCannotBeAnsweredTwice() {
        Long id = invite(InvitationType.FOOD, "sushi", today);
        InvitationResponse rejected = invitations.replyToInvitation(winston.getId(), id,
            new InvitationReplyRequest(InvitationStatus.REJECTED, "sorry, working late"));

        assertEquals(InvitationStatus.REJECTED, rejected.status());
        assertEquals("sorry, working late", rejected.notes().reply());
        assertEquals(409, status(() -> invitations.replyToInvitation(winston.getId(), id,
            new InvitationReplyRequest(InvitationStatus.ACCEPTED, null))));
        assertEquals(409, status(() -> invitations.completeInvitation(kelvin.getId(), id, null, null, null, null)));
    }

    @Test void createRejectsBadInput() {
        assertEquals(401, status(() -> invitations.createInvitation(null, request(winston, today))));
        assertEquals(401, status(() -> invitations.createInvitation(-1L, request(winston, today))));
        assertEquals(400, status(() -> invitations.createInvitation(kelvin.getId(), null)));
        assertEquals(400, status(() -> invitations.createInvitation(kelvin.getId(),
            new InvitationCreateRequest(null, InvitationType.FOOD, "x", today, null))));
        assertEquals(400, status(() -> invitations.createInvitation(kelvin.getId(),
            new InvitationCreateRequest(winston.getId(), null, "x", today, null))));
        assertEquals(400, status(() -> invitations.createInvitation(kelvin.getId(), request(kelvin, today))));
        assertEquals(404, status(() -> invitations.createInvitation(kelvin.getId(),
            new InvitationCreateRequest(999_999L, InvitationType.FOOD, "x", today, null))));
        assertEquals(403, status(() -> invitations.createInvitation(kelvin.getId(), request(stranger, today))));
        assertEquals(400, status(() -> invitations.createInvitation(kelvin.getId(),
            new InvitationCreateRequest(winston.getId(), InvitationType.FOOD, null, today, null))));
        assertEquals(400, status(() -> invitations.createInvitation(kelvin.getId(),
            new InvitationCreateRequest(winston.getId(), InvitationType.FOOD, "   ", today, null))));
        assertEquals(400, status(() -> invitations.createInvitation(kelvin.getId(),
            new InvitationCreateRequest(winston.getId(), InvitationType.FOOD, "x".repeat(41), today, null))));
        assertEquals(400, status(() -> invitations.createInvitation(kelvin.getId(), request(winston, null))));
        assertEquals(400, status(() -> invitations.createInvitation(kelvin.getId(), request(winston, today.minusDays(1)))));
        assertEquals(400, status(() -> invitations.createInvitation(kelvin.getId(), request(winston, today.plusDays(4)))));
        assertEquals(InvitationStatus.INVITED,
            invitations.createInvitation(kelvin.getId(), request(winston, today.plusDays(3))).status());
    }

    @Test void notesAreLimitedTo30WordsAnd150Characters() {
        String thirtyOneWords = "word ".repeat(31);
        assertEquals(400, status(() -> invitations.createInvitation(kelvin.getId(),
            new InvitationCreateRequest(winston.getId(), InvitationType.FOOD, "x", today, thirtyOneWords))));
        assertEquals(400, status(() -> invitations.createInvitation(kelvin.getId(),
            new InvitationCreateRequest(winston.getId(), InvitationType.FOOD, "x", today, "好".repeat(151)))));
        assertEquals("word ".repeat(30).strip(), invitations.createInvitation(kelvin.getId(),
            new InvitationCreateRequest(winston.getId(), InvitationType.FOOD, "x", today, "word ".repeat(30))).notes().invite());
    }

    @Test void replyChecksDecisionReceiverIdAndExpiry() {
        Long id = invite(InvitationType.FOOD, "ramen", today);

        assertEquals(400, status(() -> invitations.replyToInvitation(winston.getId(), id, null)));
        assertEquals(400, status(() -> invitations.replyToInvitation(winston.getId(), id,
            new InvitationReplyRequest(InvitationStatus.COMPLETED, null))));
        assertEquals(400, status(() -> invitations.replyToInvitation(winston.getId(), null,
            new InvitationReplyRequest(InvitationStatus.ACCEPTED, null))));
        assertEquals(400, status(() -> invitations.replyToInvitation(winston.getId(), 0L,
            new InvitationReplyRequest(InvitationStatus.ACCEPTED, null))));
        assertEquals(404, status(() -> invitations.replyToInvitation(winston.getId(), 999_999L,
            new InvitationReplyRequest(InvitationStatus.ACCEPTED, null))));
        assertEquals(403, status(() -> invitations.replyToInvitation(kelvin.getId(), id,
            new InvitationReplyRequest(InvitationStatus.ACCEPTED, null))));

        Invitation stored = invitationRepository.findById(id).orElseThrow();
        stored.setPlanDate(today.minusDays(1));
        invitationRepository.saveAndFlush(stored);
        assertEquals(409, status(() -> invitations.replyToInvitation(winston.getId(), id,
            new InvitationReplyRequest(InvitationStatus.ACCEPTED, null))));
    }

    @Test void completeChecksParticipantStatusLogAndPhoto() {
        Long food = acceptedInvite(InvitationType.FOOD);
        Long activity = acceptedInvite(InvitationType.ACTIVITY);
        ActivityLog kelvinsRun = activityLog(kelvin, null);
        ActivityLog deletedRun = activityLog(kelvin, LocalDateTime.now());
        ActivityLog winstonsRun = activityLog(winston, null);

        assertEquals(403, status(() -> invitations.completeInvitation(stranger.getId(), food, null, null, null, null)));
        assertEquals(400, status(() -> invitations.completeInvitation(kelvin.getId(), food, null, kelvinsRun.getId(), null, null)));
        assertEquals(400, status(() -> invitations.completeInvitation(kelvin.getId(), activity, null, 999_999L, null, null)));
        assertEquals(400, status(() -> invitations.completeInvitation(kelvin.getId(), activity, null, deletedRun.getId(), null, null)));
        assertEquals(400, status(() -> invitations.completeInvitation(kelvin.getId(), activity, null, winstonsRun.getId(), null, null)));
        assertEquals(400, status(() -> invitations.completeInvitation(kelvin.getId(), food, null, null, new byte[1_048_577], "image/jpeg")));
        assertEquals(400, status(() -> invitations.completeInvitation(kelvin.getId(), food, null, null, JPEG, "image/svg+xml")));
        assertEquals(400, status(() -> invitations.completeInvitation(kelvin.getId(), food, null, null, JPEG, null)));

        // An empty photo counts as no photo
        assertFalse(invitations.completeInvitation(kelvin.getId(), food, null, null, new byte[0], null).hasPhoto());
        assertEquals(409, status(() -> invitations.completeInvitation(winston.getId(), food, null, null, null, null)));

        Long pending = invite(InvitationType.FOOD, "pho", today);
        assertEquals(409, status(() -> invitations.completeInvitation(kelvin.getId(), pending, null, null, null, null)));
    }

    @Test void photosAreOnlyForParticipants() {
        Long id = acceptedInvite(InvitationType.FOOD);
        invitations.completeInvitation(kelvin.getId(), id, null, null, JPEG, "image/png");

        assertEquals(403, status(() -> invitations.getPhoto(stranger.getId(), id)));
        assertEquals(404, status(() -> invitations.getPhoto(kelvin.getId(), 999_999L)));
        assertEquals(401, status(() -> invitations.getPhoto(null, id)));
        assertEquals(401, status(() -> invitations.getInvitations(null)));
    }

    @Test void photosOlderThanSevenDaysAreDeletedAndTheRestKept() {
        Long old = acceptedInvite(InvitationType.FOOD);
        Long recent = acceptedInvite(InvitationType.FOOD);
        invitations.completeInvitation(kelvin.getId(), old, null, null, JPEG, "image/jpeg");
        invitations.completeInvitation(kelvin.getId(), recent, null, null, JPEG, "image/jpeg");
        Invitation stored = invitationRepository.findById(old).orElseThrow();
        stored.setCompletedAt(LocalDateTime.now().minusDays(8));
        invitationRepository.saveAndFlush(stored);

        assertEquals(1, invitations.deleteExpiredPhotos());
        entityManager.clear();

        assertFalse(invitationRepository.findById(old).orElseThrow().isHasPhoto());
        assertTrue(photoRepository.findById(old).isEmpty());
        assertTrue(invitationRepository.findById(recent).orElseThrow().isHasPhoto());
        assertTrue(photoRepository.findById(recent).isPresent());
        assertEquals(0, invitations.deleteExpiredPhotos());
    }

    private Long acceptedInvite(InvitationType type) {
        Long id = invite(type, "together", today);
        invitations.replyToInvitation(winston.getId(), id, new InvitationReplyRequest(InvitationStatus.ACCEPTED, null));
        return id;
    }

    private Long invite(InvitationType type, String title, LocalDate date) {
        return invitations.createInvitation(kelvin.getId(),
            new InvitationCreateRequest(winston.getId(), type, title, date, null)).id();
    }

    private InvitationCreateRequest request(User receiver, LocalDate date) {
        return new InvitationCreateRequest(receiver.getId(), InvitationType.FOOD, "beef noodles", date, null);
    }

    private static int status(Runnable call) {
        return assertThrows(ResponseStatusException.class, call::run).getStatusCode().value();
    }

    private static List<Long> ids(List<InvitationResponse> list) {
        return list.stream().map(InvitationResponse::id).toList();
    }

    private void friends(User a, User b) {
        Friendship friendship = new Friendship();
        friendship.setRequester(a);
        friendship.setReceiver(b);
        friendship.setStatus(FriendshipStatus.ACCEPTED);
        friendships.saveAndFlush(friendship);
    }

    private ActivityLog activityLog(User owner, LocalDateTime deletedAt) {
        ActivityReference reference = references.findAll().stream()
            .filter(r -> r.getActivityName().equals("Running"))
            .findFirst()
            .orElseGet(() -> {
                ActivityReference created = new ActivityReference();
                created.setActivityName("Running");
                created.setDetail1Name("Distance");
                created.setDetail1Unit("km");
                created.setDetail1PointPerUnit(1.0);
                created.setDetail1MaxScoredValue(20.0);
                created.setDetail2Name("Duration");
                created.setDetail2Unit("minutes");
                created.setDetail2PointPerUnit(0.5);
                created.setDetail2MaxScoredValue(120.0);
                return references.saveAndFlush(created);
            });
        ActivityLog log = new ActivityLog();
        log.setUser(owner);
        log.setActivityReference(reference);
        log.setDetail1Value(5.0);
        log.setDetail2Value(30.0);
        log.setEventAt(LocalDateTime.now());
        log.setDeletedAt(deletedAt);
        return activityLogs.saveAndFlush(log);
    }

    private User user(String username, String name) {
        User user = new User();
        user.setUsername(username);
        user.setEmail(username + "@example.com");
        user.setPassword("encoded");
        user.setName(name);
        return users.saveAndFlush(user);
    }
}
