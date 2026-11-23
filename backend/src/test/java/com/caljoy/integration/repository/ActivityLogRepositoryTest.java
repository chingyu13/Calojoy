package com.caljoy.integration.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.caljoy.model.ActivityLog;
import com.caljoy.model.ActivityReference;
import com.caljoy.model.User;
import com.caljoy.repository.ActivityLogRepository;
import com.caljoy.repository.ActivityReferenceRepository;
import com.caljoy.repository.UserRepository;

@DataJpaTest
class ActivityLogRepositoryTest {

    private static final LocalDateTime LOWER =
        LocalDateTime.of(2026, 9, 15, 9, 0);
    private static final LocalDateTime MIDDLE =
        LocalDateTime.of(2026, 9, 16, 9, 0);
    private static final LocalDateTime UPPER =
        LocalDateTime.of(2026, 9, 17, 9, 0);
    private static final LocalDateTime DELETED_AT =
        LocalDateTime.of(2026, 9, 18, 12, 0);

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private ActivityReferenceRepository activityReferenceRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void listMethodsApplyOwnershipSoftDeleteAndDescendingOrder() {
        User userA = saveUser("activity-list-a");
        User userB = saveUser("activity-list-b");
        ActivityReference reference = saveActivityReference("List activity");
        ActivityLog olderActive = saveActivityLog(userA, reference, LOWER, null);
        ActivityLog deleted = saveActivityLog(
            userA,
            reference,
            MIDDLE,
            DELETED_AT
        );
        ActivityLog newerActive = saveActivityLog(userA, reference, UPPER, null);
        saveActivityLog(userB, reference, UPPER.plusDays(1), null);
        entityManager.clear();

        List<ActivityLog> includingDeleted = activityLogRepository.findByUserId(
            userA.getId(),
            descendingPageable()
        );
        List<ActivityLog> activeOnly =
            activityLogRepository.findByUserIdAndDeletedAtIsNull(
                userA.getId(),
                descendingPageable()
            );

        assertEquals(
            List.of(newerActive.getId(), deleted.getId(), olderActive.getId()),
            ids(includingDeleted)
        );
        assertEquals(
            List.of(newerActive.getId(), olderActive.getId()),
            ids(activeOnly)
        );
    }

    @Test
    void beforeMethodsUseExclusiveBoundaryAndRespectDeletedFilter() {
        User user = saveUser("activity-before");
        ActivityReference reference = saveActivityReference("Before activity");
        ActivityLog deletedBefore = saveActivityLog(
            user,
            reference,
            LOWER.minusHours(1),
            DELETED_AT
        );
        ActivityLog activeBefore = saveActivityLog(user, reference, LOWER, null);
        saveActivityLog(user, reference, MIDDLE, null);
        saveActivityLog(user, reference, UPPER, null);
        entityManager.clear();

        List<ActivityLog> includingDeleted =
            activityLogRepository.findByUserIdAndEventAtBefore(
                user.getId(),
                MIDDLE,
                descendingPageable()
            );
        List<ActivityLog> activeOnly = activityLogRepository
            .findByUserIdAndDeletedAtIsNullAndEventAtBefore(
                user.getId(),
                MIDDLE,
                descendingPageable()
            );

        assertEquals(
            List.of(activeBefore.getId(), deletedBefore.getId()),
            ids(includingDeleted)
        );
        assertEquals(List.of(activeBefore.getId()), ids(activeOnly));
    }

    @Test
    void afterMethodsUseExclusiveBoundaryAndRespectDeletedFilter() {
        User user = saveUser("activity-after");
        ActivityReference reference = saveActivityReference("After activity");
        saveActivityLog(user, reference, LOWER, null);
        saveActivityLog(user, reference, MIDDLE, null);
        ActivityLog activeAfter = saveActivityLog(user, reference, UPPER, null);
        ActivityLog deletedAfter = saveActivityLog(
            user,
            reference,
            UPPER.plusHours(1),
            DELETED_AT
        );
        entityManager.clear();

        List<ActivityLog> includingDeleted =
            activityLogRepository.findByUserIdAndEventAtAfter(
                user.getId(),
                MIDDLE,
                descendingPageable()
            );
        List<ActivityLog> activeOnly = activityLogRepository
            .findByUserIdAndDeletedAtIsNullAndEventAtAfter(
                user.getId(),
                MIDDLE,
                descendingPageable()
            );

        assertEquals(
            List.of(deletedAfter.getId(), activeAfter.getId()),
            ids(includingDeleted)
        );
        assertEquals(List.of(activeAfter.getId()), ids(activeOnly));
    }

    @Test
    void betweenMethodsUseInclusiveBoundariesAndRespectDeletedFilter() {
        User user = saveUser("activity-between");
        ActivityReference reference = saveActivityReference("Between activity");
        saveActivityLog(user, reference, LOWER.minusDays(1), null);
        ActivityLog atLower = saveActivityLog(user, reference, LOWER, null);
        ActivityLog atMiddle = saveActivityLog(user, reference, MIDDLE, null);
        ActivityLog deletedInside = saveActivityLog(
            user,
            reference,
            MIDDLE.plusHours(1),
            DELETED_AT
        );
        ActivityLog atUpper = saveActivityLog(user, reference, UPPER, null);
        saveActivityLog(user, reference, UPPER.plusDays(1), null);
        entityManager.clear();

        List<ActivityLog> includingDeleted =
            activityLogRepository.findByUserIdAndEventAtBetween(
                user.getId(),
                LOWER,
                UPPER,
                descendingPageable()
            );
        List<ActivityLog> activeOnly = activityLogRepository
            .findByUserIdAndDeletedAtIsNullAndEventAtBetween(
                user.getId(),
                LOWER,
                UPPER,
                descendingPageable()
            );

        assertEquals(
            List.of(
                atUpper.getId(),
                deletedInside.getId(),
                atMiddle.getId(),
                atLower.getId()
            ),
            ids(includingDeleted)
        );
        assertEquals(
            List.of(atUpper.getId(), atMiddle.getId(), atLower.getId()),
            ids(activeOnly)
        );
    }

    @Test
    void findByIdAndUserIdEnforcesOwnershipAndLoadsReference() {
        User owner = saveUser("activity-owner");
        User otherUser = saveUser("activity-other");
        ActivityReference reference = saveActivityReference("Repository running");
        ActivityLog saved = saveActivityLog(owner, reference, MIDDLE, null);
        entityManager.clear();

        ActivityLog result = activityLogRepository
            .findByIdAndUserId(saved.getId(), owner.getId())
            .orElseThrow();

        assertEquals(saved.getId(), result.getId());
        assertEquals(reference.getId(), result.getActivityReference().getId());
        assertEquals(
            "Repository running",
            result.getActivityReference().getActivityName()
        );
        assertFalse(
            activityLogRepository.findByIdAndUserId(
                saved.getId(),
                otherUser.getId()
            ).isPresent()
        );
    }

    private User saveUser(String username) {
        User user = new User();
        user.setEmail(username + "@example.com");
        user.setUsername(username);
        user.setPassword("encoded-password");
        return userRepository.saveAndFlush(user);
    }

    private ActivityReference saveActivityReference(String name) {
        ActivityReference reference = new ActivityReference();
        reference.setActivityName(name);
        reference.setDetail1Name("Distance");
        reference.setDetail1Unit("km");
        reference.setDetail1PointPerUnit(1.0);
        reference.setDetail1MaxScoredValue(20.0);
        reference.setDetail2Name("Duration");
        reference.setDetail2Unit("minutes");
        reference.setDetail2PointPerUnit(0.5);
        reference.setDetail2MaxScoredValue(120.0);
        return activityReferenceRepository.saveAndFlush(reference);
    }

    private ActivityLog saveActivityLog(
            User user,
            ActivityReference reference,
            LocalDateTime eventAt,
            LocalDateTime deletedAt) {
        ActivityLog log = new ActivityLog();
        log.setUser(user);
        log.setActivityReference(reference);
        log.setDetail1Value(5.0);
        log.setEventAt(eventAt);
        log.setDeletedAt(deletedAt);
        return activityLogRepository.saveAndFlush(log);
    }

    private Pageable descendingPageable() {
        return PageRequest.of(
            0,
            10,
            Sort.by(Sort.Direction.DESC, "eventAt")
        );
    }

    private List<Long> ids(List<ActivityLog> logs) {
        return logs.stream().map(ActivityLog::getId).toList();
    }
}
