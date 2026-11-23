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

import com.caljoy.model.FoodLog;
import com.caljoy.model.FoodLogItem;
import com.caljoy.model.User;
import com.caljoy.model.enums.NutritionSource;
import com.caljoy.repository.FoodLogRepository;
import com.caljoy.repository.UserRepository;

@DataJpaTest
class FoodLogRepositoryTest {

    private static final LocalDateTime LOWER =
        LocalDateTime.of(2026, 9, 15, 9, 0);
    private static final LocalDateTime MIDDLE =
        LocalDateTime.of(2026, 9, 16, 9, 0);
    private static final LocalDateTime UPPER =
        LocalDateTime.of(2026, 9, 17, 9, 0);
    private static final LocalDateTime DELETED_AT =
        LocalDateTime.of(2026, 9, 18, 12, 0);

    @Autowired
    private FoodLogRepository foodLogRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void listMethodsApplyOwnershipSoftDeleteAndDescendingOrder() {
        User userA = saveUser("food-list-a");
        User userB = saveUser("food-list-b");
        FoodLog olderActive = saveFoodLog(userA, LOWER, null);
        FoodLog deleted = saveFoodLog(userA, MIDDLE, DELETED_AT);
        FoodLog newerActive = saveFoodLog(userA, UPPER, null);
        saveFoodLog(userB, UPPER.plusDays(1), null);
        entityManager.clear();

        List<FoodLog> includingDeleted = foodLogRepository.findByUserId(
            userA.getId(),
            descendingPageable()
        );
        List<FoodLog> activeOnly =
            foodLogRepository.findByUserIdAndDeletedAtIsNull(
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
        User user = saveUser("food-before");
        FoodLog deletedBefore = saveFoodLog(
            user,
            LOWER.minusHours(1),
            DELETED_AT
        );
        FoodLog activeBefore = saveFoodLog(user, LOWER, null);
        saveFoodLog(user, MIDDLE, null);
        saveFoodLog(user, UPPER, null);
        entityManager.clear();

        List<FoodLog> includingDeleted =
            foodLogRepository.findByUserIdAndEventAtBefore(
                user.getId(),
                MIDDLE,
                descendingPageable()
            );
        List<FoodLog> activeOnly = foodLogRepository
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
        User user = saveUser("food-after");
        saveFoodLog(user, LOWER, null);
        saveFoodLog(user, MIDDLE, null);
        FoodLog activeAfter = saveFoodLog(user, UPPER, null);
        FoodLog deletedAfter = saveFoodLog(
            user,
            UPPER.plusHours(1),
            DELETED_AT
        );
        entityManager.clear();

        List<FoodLog> includingDeleted =
            foodLogRepository.findByUserIdAndEventAtAfter(
                user.getId(),
                MIDDLE,
                descendingPageable()
            );
        List<FoodLog> activeOnly = foodLogRepository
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
        User user = saveUser("food-between");
        saveFoodLog(user, LOWER.minusDays(1), null);
        FoodLog atLower = saveFoodLog(user, LOWER, null);
        FoodLog atMiddle = saveFoodLog(user, MIDDLE, null);
        FoodLog deletedInside = saveFoodLog(
            user,
            MIDDLE.plusHours(1),
            DELETED_AT
        );
        FoodLog atUpper = saveFoodLog(user, UPPER, null);
        saveFoodLog(user, UPPER.plusDays(1), null);
        entityManager.clear();

        List<FoodLog> includingDeleted =
            foodLogRepository.findByUserIdAndEventAtBetween(
                user.getId(),
                LOWER,
                UPPER,
                descendingPageable()
            );
        List<FoodLog> activeOnly = foodLogRepository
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
    void findByIdAndUserIdEnforcesOwnershipAndLoadsItems() {
        User owner = saveUser("food-owner");
        User otherUser = saveUser("food-other");
        FoodLog log = new FoodLog();
        log.setUser(owner);
        log.setEventAt(MIDDLE);
        FoodLogItem item = foodLogItem();
        log.getItems().add(item);
        FoodLog saved = foodLogRepository.saveAndFlush(log);
        Long itemId = saved.getItems().get(0).getId();
        entityManager.clear();

        FoodLog result = foodLogRepository
            .findByIdAndUserId(saved.getId(), owner.getId())
            .orElseThrow();

        assertEquals(saved.getId(), result.getId());
        assertEquals(1, result.getItems().size());
        assertEquals(itemId, result.getItems().get(0).getId());
        assertEquals("Repository meal", result.getItems().get(0).getFoodName());
        assertEquals(250.0, result.getItems().get(0).getCalories());
        assertEquals(
            NutritionSource.MANUAL,
            result.getItems().get(0).getNutritionSource()
        );
        assertFalse(
            foodLogRepository.findByIdAndUserId(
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

    private FoodLog saveFoodLog(
            User user,
            LocalDateTime eventAt,
            LocalDateTime deletedAt) {
        FoodLog log = new FoodLog();
        log.setUser(user);
        log.setEventAt(eventAt);
        log.setDeletedAt(deletedAt);
        return foodLogRepository.saveAndFlush(log);
    }

    private FoodLogItem foodLogItem() {
        FoodLogItem item = new FoodLogItem();
        item.setFoodName("Repository meal");
        item.setWeightG(150.0);
        item.setCalories(250.0);
        item.setProteinG(15.0);
        item.setCarbsG(30.0);
        item.setFatG(7.0);
        item.setNutritionSource(NutritionSource.MANUAL);
        return item;
    }

    private Pageable descendingPageable() {
        return PageRequest.of(
            0,
            10,
            Sort.by(Sort.Direction.DESC, "eventAt")
        );
    }

    private List<Long> ids(List<FoodLog> logs) {
        return logs.stream().map(FoodLog::getId).toList();
    }
}
