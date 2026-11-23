package com.caljoy.unit.service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.caljoy.dto.ActivityLogRequest;
import com.caljoy.dto.FoodLogItemRequest;
import com.caljoy.dto.FoodLogRequest;
import com.caljoy.model.ActivityLog;
import com.caljoy.model.ActivityReference;
import com.caljoy.model.FoodLog;
import com.caljoy.model.FoodLogItem;
import com.caljoy.model.FoodReference;
import com.caljoy.model.User;
import com.caljoy.model.enums.NutritionSource;
import com.caljoy.repository.ActivityLogRepository;
import com.caljoy.repository.ActivityReferenceRepository;
import com.caljoy.repository.FoodLogRepository;
import com.caljoy.repository.FoodReferenceRepository;
import com.caljoy.service.LogService;
import com.caljoy.service.StreakChallengeService;
import com.caljoy.service.UserService;
import com.caljoy.service.XpService;

@ExtendWith(MockitoExtension.class)
class LogServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long LOG_ID = 10L;
    private static final Long REFERENCE_ID = 20L;
    private static final int PAGE = 1;
    private static final int LIMIT = 5;

    @Mock
    private FoodLogRepository foodLogRepository;

    @Mock
    private FoodReferenceRepository foodReferenceRepository;

    @Mock
    private ActivityLogRepository activityLogRepository;

    @Mock
    private ActivityReferenceRepository activityReferenceRepository;

    @Mock
    private UserService userService;

    @Mock
    private XpService xpService;

    @Mock
    private StreakChallengeService streakChallengeService;

    @InjectMocks
    private LogService logService;

    @ParameterizedTest
    @NullAndEmptySource
    void createFoodLogRejectsMissingItemsWithoutPersistenceOrXp(List<FoodLogItemRequest> items) {
        User user = new User();
        FoodLogRequest request = foodRequest(LocalDateTime.now().minusHours(1), items);
        // Allow the old implementation to finish, exposing acceptance rather than a null mock return.
        lenient().when(userService.requireUser(USER_ID)).thenReturn(user);
        lenient().when(foodLogRepository.save(any(FoodLog.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
            () -> logService.createFoodLog(USER_ID, request));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("At least one food item is required.", error.getReason());
        verifyNoInteractions(userService, foodLogRepository, foodReferenceRepository,
            xpService, streakChallengeService);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void updateFoodLogRejectsMissingItemsWithoutChangingTheOriginal(List<FoodLogItemRequest> items) {
        LocalDateTime originalTime = LocalDateTime.now().minusHours(2);
        FoodLogItem originalItem = new FoodLogItem();
        originalItem.setId(501L);
        originalItem.setFoodName("Original meal");
        originalItem.setCalories(200.0);
        FoodLog original = new FoodLog();
        original.setUser(new User());
        original.setEventAt(originalTime);
        original.getItems().add(originalItem);
        when(foodLogRepository.findByIdAndUserId(LOG_ID, USER_ID)).thenReturn(Optional.of(original));
        FoodLogRequest request = foodRequest(originalTime.plusMinutes(10), items);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
            () -> logService.updateFoodLog(USER_ID, LOG_ID, request));

        assertAll(
            () -> assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode()),
            () -> assertEquals("At least one food item is required.", error.getReason()),
            () -> assertEquals(originalTime, original.getEventAt()),
            () -> assertEquals(List.of(originalItem), original.getItems()),
            () -> assertEquals(501L, originalItem.getId()),
            () -> assertEquals("Original meal", originalItem.getFoodName()),
            () -> assertEquals(200.0, originalItem.getCalories()),
            () -> assertNull(original.getDeletedAt())
        );
        verify(foodLogRepository, never()).save(any());
        verifyNoInteractions(foodReferenceRepository, userService, xpService, streakChallengeService);
    }

    @Test
    void updateFoodLogWithOneItemPreservesReplacementAndCrossDayXpProcessing() {
        User user = new User();
        LocalDateTime newTime = LocalDateTime.now().minusHours(1);
        LocalDateTime oldTime = newTime.minusDays(1);
        FoodLog original = new FoodLog();
        original.setUser(user);
        original.setEventAt(oldTime);
        original.getItems().add(new FoodLogItem());
        when(foodLogRepository.findByIdAndUserId(LOG_ID, USER_ID)).thenReturn(Optional.of(original));
        FoodLogItemRequest item = foodItem(null, "Replacement meal", NutritionSource.MANUAL);

        FoodLog result = logService.updateFoodLog(USER_ID, LOG_ID, foodRequest(newTime, List.of(item)));

        assertSame(original, result);
        assertEquals(newTime, result.getEventAt());
        assertEquals(1, result.getItems().size());
        FoodLogItem savedItem = result.getItems().get(0);
        assertAll(
            () -> assertEquals(item.foodName(), savedItem.getFoodName()),
            () -> assertEquals(item.weightG(), savedItem.getWeightG()),
            () -> assertEquals(item.calories(), savedItem.getCalories()),
            () -> assertEquals(item.proteinG(), savedItem.getProteinG()),
            () -> assertEquals(item.carbsG(), savedItem.getCarbsG()),
            () -> assertEquals(item.fatG(), savedItem.getFatG()),
            () -> assertEquals(item.nutritionSource(), savedItem.getNutritionSource()),
            () -> assertNull(savedItem.getFoodReference())
        );
        verify(xpService).updateNutritionBonus(user, oldTime.toLocalDate());
        verify(xpService).updateNutritionBonus(user, newTime.toLocalDate());
        verify(foodLogRepository, never()).save(any());
        verifyNoInteractions(foodReferenceRepository, streakChallengeService);
    }

    @Test
    void createFoodLogMapsManualAndReferencedItems() {
        User user = new User();
        FoodReference reference = new FoodReference();
        reference.setId(REFERENCE_ID);
        FoodLogItemRequest manualItem = foodItem(null, "Homemade soup", NutritionSource.MANUAL);
        FoodLogItemRequest referencedItem = foodItem(
            REFERENCE_ID,
            "Reference food",
            NutritionSource.DB
        );
        FoodLogRequest request = new FoodLogRequest(
            LocalDateTime.now().minusHours(47),
            null,
            List.of(manualItem, referencedItem)
        );
        when(userService.requireUser(USER_ID)).thenReturn(user);
        when(foodReferenceRepository.findById(REFERENCE_ID)).thenReturn(Optional.of(reference));
        when(foodLogRepository.save(any(FoodLog.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        FoodLog result = logService.createFoodLog(USER_ID, request);

        assertEquals(2, result.getItems().size());
        FoodLogItem first = result.getItems().get(0);
        assertNull(first.getFoodReference());
        assertEquals(manualItem.foodName(), first.getFoodName());
        assertEquals(manualItem.weightG(), first.getWeightG());
        assertEquals(manualItem.calories(), first.getCalories());
        assertEquals(manualItem.proteinG(), first.getProteinG());
        assertEquals(manualItem.carbsG(), first.getCarbsG());
        assertEquals(manualItem.fatG(), first.getFatG());
        assertEquals(manualItem.nutritionSource(), first.getNutritionSource());
        assertSame(reference, result.getItems().get(1).getFoodReference());
        verify(foodLogRepository).save(result);
        verify(foodReferenceRepository).findById(REFERENCE_ID);
        verify(xpService).updateNutritionBonus(user, request.eventAt().toLocalDate());
    }

    @Test
    void createFoodLogRejectsMissingFoodReference() {
        User user = new User();
        FoodLogRequest request = foodRequest(
            LocalDateTime.now().minusHours(1),
            List.of(foodItem(REFERENCE_ID, "Missing food", NutritionSource.DB))
        );
        when(userService.requireUser(USER_ID)).thenReturn(user);
        when(foodReferenceRepository.findById(REFERENCE_ID)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> logService.createFoodLog(USER_ID, request)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(foodLogRepository, never()).save(any());
        verifyNoInteractions(xpService);
    }

    @Test
    void createFoodLogRejectsFutureEventBeforeLoadingUser() {
        FoodLogRequest request = foodRequest(
            LocalDateTime.now().plusHours(1),
            List.of()
        );

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> logService.createFoodLog(USER_ID, request)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verifyNoInteractions(userService, foodLogRepository, foodReferenceRepository, xpService);
    }

    @Test
    void createActivityLogRejectsEventOlderThanTwoDays() {
        ActivityLogRequest request = activityRequest(LocalDateTime.now().minusHours(49));

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> logService.createActivityLog(USER_ID, request)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verifyNoInteractions(userService, activityLogRepository, activityReferenceRepository, xpService);
    }

    @Test
    void createActivityLogAcceptsEventInsideTwoDayWindowAndMapsValues() {
        User user = new User();
        ActivityReference reference = new ActivityReference();
        reference.setId(REFERENCE_ID);
        ActivityLogRequest request = activityRequest(LocalDateTime.now().minusHours(47));
        when(userService.requireUser(USER_ID)).thenReturn(user);
        when(activityReferenceRepository.findById(REFERENCE_ID))
            .thenReturn(Optional.of(reference));
        when(activityLogRepository.save(any(ActivityLog.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        ActivityLog result = logService.createActivityLog(USER_ID, request);

        assertSame(user, result.getUser());
        assertSame(reference, result.getActivityReference());
        assertEquals(request.detail1Value(), result.getDetail1Value());
        assertEquals(request.detail2Value(), result.getDetail2Value());
        assertEquals(request.caloriesBurned(), result.getCaloriesBurned());
        assertEquals(request.notes(), result.getNotes());
        assertEquals(request.eventAt(), result.getEventAt());
        verify(activityLogRepository).save(result);
        verify(xpService).updateActivityXp(user, request.eventAt().toLocalDate());
    }

    @Test
    void createActivityLogRejectsSameActivityAtSameTime() {
        ActivityLogRequest request = activityRequest(LocalDateTime.now().minusHours(1));
        ActivityLog existing = new ActivityLog();
        existing.setId(LOG_ID);
        when(userService.requireUser(USER_ID)).thenReturn(new User());
        when(activityLogRepository.findByUserIdAndActivityReferenceIdAndEventAtAndDeletedAtIsNull(
            USER_ID, REFERENCE_ID, request.eventAt()
        )).thenReturn(List.of(existing));

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> logService.createActivityLog(USER_ID, request)
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(activityLogRepository, never()).save(any());
        verifyNoInteractions(xpService, streakChallengeService);
    }

    @Test
    void updateActivityLogMayKeepItsOwnTime() {
        User user = new User();
        ActivityReference reference = new ActivityReference();
        reference.setId(REFERENCE_ID);
        ActivityLog existing = new ActivityLog();
        existing.setId(LOG_ID);
        existing.setUser(user);
        existing.setEventAt(LocalDateTime.now().minusHours(1));
        ActivityLogRequest request = activityRequest(existing.getEventAt());
        when(activityLogRepository.findByIdAndUserId(LOG_ID, USER_ID)).thenReturn(Optional.of(existing));
        when(activityLogRepository.findByUserIdAndActivityReferenceIdAndEventAtAndDeletedAtIsNull(
            USER_ID, REFERENCE_ID, request.eventAt()
        )).thenReturn(List.of(existing));
        when(activityReferenceRepository.findById(REFERENCE_ID)).thenReturn(Optional.of(reference));

        ActivityLog result = logService.updateActivityLog(USER_ID, LOG_ID, request);

        assertEquals(request.detail1Value(), result.getDetail1Value());
    }

    @Test
    void createActivityLogRejectsMissingActivityReference() {
        User user = new User();
        ActivityLogRequest request = activityRequest(LocalDateTime.now().minusHours(1));
        when(userService.requireUser(USER_ID)).thenReturn(user);
        when(activityReferenceRepository.findById(REFERENCE_ID)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> logService.createActivityLog(USER_ID, request)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(activityLogRepository, never()).save(any());
        verifyNoInteractions(xpService);
    }

    @Test
    void updateFoodLogRejectsLogOutsideUserOwnership() {
        FoodLogRequest request = foodRequest(LocalDateTime.now().minusHours(1), List.of());
        when(foodLogRepository.findByIdAndUserId(LOG_ID, USER_ID)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> logService.updateFoodLog(USER_ID, LOG_ID, request)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verifyNoInteractions(xpService);
    }

    @Test
    void deletingALogLeavesTheUserAndProfilePictureUntouched() {
        FoodLog foodLog = new FoodLog();
        foodLog.setUser(new User());
        foodLog.setEventAt(LocalDateTime.now().minusHours(2));
        when(foodLogRepository.findByIdAndUserId(LOG_ID, USER_ID)).thenReturn(Optional.of(foodLog));

        logService.deleteFoodLog(USER_ID, LOG_ID);

        // XP may drop below the level of the saved picture; it is kept, not swapped.
        verifyNoInteractions(userService);
    }

    @Test
    void updateFoodLogRejectsDeletedLog() {
        FoodLog deleted = new FoodLog();
        deleted.setEventAt(LocalDateTime.now().minusHours(2));
        deleted.setDeletedAt(LocalDateTime.now().minusHours(1));
        when(foodLogRepository.findByIdAndUserId(LOG_ID, USER_ID)).thenReturn(Optional.of(deleted));

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> logService.updateFoodLog(USER_ID, LOG_ID,
                foodRequest(LocalDateTime.now().minusHours(1), List.of()))
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("This record has been deleted.", exception.getReason());
        verifyNoInteractions(xpService);
    }

    @Test
    void updateActivityLogRejectsDeletedLog() {
        ActivityLog deleted = new ActivityLog();
        deleted.setEventAt(LocalDateTime.now().minusHours(2));
        deleted.setDeletedAt(LocalDateTime.now().minusHours(1));
        when(activityLogRepository.findByIdAndUserId(LOG_ID, USER_ID)).thenReturn(Optional.of(deleted));

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> logService.updateActivityLog(USER_ID, LOG_ID,
                activityRequest(LocalDateTime.now().minusHours(1)))
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        assertEquals("This record has been deleted.", exception.getReason());
        verifyNoInteractions(xpService, activityReferenceRepository);
    }

    @Test
    void getFoodLogRejectsLogOutsideUserOwnership() {
        when(foodLogRepository.findByIdAndUserId(LOG_ID, USER_ID)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> logService.getFoodLog(USER_ID, LOG_ID)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void updateActivityLogRejectsLogOutsideUserOwnership() {
        ActivityLogRequest request = activityRequest(LocalDateTime.now().minusHours(1));
        when(activityLogRepository.findByIdAndUserId(LOG_ID, USER_ID))
            .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> logService.updateActivityLog(USER_ID, LOG_ID, request)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verifyNoInteractions(xpService);
    }

    @Test
    void getActivityLogRejectsLogOutsideUserOwnership() {
        when(activityLogRepository.findByIdAndUserId(LOG_ID, USER_ID))
            .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> logService.getActivityLog(USER_ID, LOG_ID)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void getFoodLogsUsesBetweenFilterIncludingDeleted() {
        LocalDateTime after = LocalDateTime.of(2026, 9, 1, 0, 0);
        LocalDateTime before = LocalDateTime.of(2026, 9, 8, 0, 0);
        FoodLog log = new FoodLog();
        Pageable pageable = logPageable();
        when(foodLogRepository.findByUserIdAndEventAtBetween(
            USER_ID, after, before, pageable
        )).thenReturn(List.of(log));

        List<FoodLog> result = logService.getFoodLogs(
            USER_ID, PAGE, LIMIT, before, after, true
        );

        assertEquals(List.of(log), result);
        verify(foodLogRepository).findByUserIdAndEventAtBetween(
            USER_ID, after, before, pageable
        );
    }

    @Test
    void getFoodLogsUsesBetweenFilterExcludingDeleted() {
        LocalDateTime after = LocalDateTime.of(2026, 9, 1, 0, 0);
        LocalDateTime before = LocalDateTime.of(2026, 9, 8, 0, 0);
        Pageable pageable = logPageable();
        when(foodLogRepository.findByUserIdAndDeletedAtIsNullAndEventAtBetween(
            USER_ID, after, before, pageable
        )).thenReturn(List.of());

        List<FoodLog> result = logService.getFoodLogs(
            USER_ID, PAGE, LIMIT, before, after, false
        );

        assertTrue(result.isEmpty());
        verify(foodLogRepository).findByUserIdAndDeletedAtIsNullAndEventAtBetween(
            USER_ID, after, before, pageable
        );
    }

    @Test
    void getFoodLogsUsesBeforeFilterIncludingDeleted() {
        LocalDateTime before = LocalDateTime.of(2026, 9, 8, 0, 0);
        Pageable pageable = logPageable();
        when(foodLogRepository.findByUserIdAndEventAtBefore(USER_ID, before, pageable))
            .thenReturn(List.of());

        List<FoodLog> result = logService.getFoodLogs(
            USER_ID, PAGE, LIMIT, before, null, true
        );

        assertTrue(result.isEmpty());
        verify(foodLogRepository).findByUserIdAndEventAtBefore(USER_ID, before, pageable);
    }

    @Test
    void getFoodLogsUsesBeforeFilterExcludingDeleted() {
        LocalDateTime before = LocalDateTime.of(2026, 9, 8, 0, 0);
        Pageable pageable = logPageable();
        when(foodLogRepository.findByUserIdAndDeletedAtIsNullAndEventAtBefore(
            USER_ID, before, pageable
        )).thenReturn(List.of());

        List<FoodLog> result = logService.getFoodLogs(
            USER_ID, PAGE, LIMIT, before, null, false
        );

        assertTrue(result.isEmpty());
        verify(foodLogRepository).findByUserIdAndDeletedAtIsNullAndEventAtBefore(
            USER_ID, before, pageable
        );
    }

    @Test
    void getFoodLogsUsesAfterFilterIncludingDeleted() {
        LocalDateTime after = LocalDateTime.of(2026, 9, 1, 0, 0);
        Pageable pageable = logPageable();
        when(foodLogRepository.findByUserIdAndEventAtAfter(USER_ID, after, pageable))
            .thenReturn(List.of());

        List<FoodLog> result = logService.getFoodLogs(
            USER_ID, PAGE, LIMIT, null, after, true
        );

        assertTrue(result.isEmpty());
        verify(foodLogRepository).findByUserIdAndEventAtAfter(USER_ID, after, pageable);
    }

    @Test
    void getFoodLogsUsesAfterFilterExcludingDeleted() {
        LocalDateTime after = LocalDateTime.of(2026, 9, 1, 0, 0);
        Pageable pageable = logPageable();
        when(foodLogRepository.findByUserIdAndDeletedAtIsNullAndEventAtAfter(
            USER_ID, after, pageable
        )).thenReturn(List.of());

        List<FoodLog> result = logService.getFoodLogs(
            USER_ID, PAGE, LIMIT, null, after, false
        );

        assertTrue(result.isEmpty());
        verify(foodLogRepository).findByUserIdAndDeletedAtIsNullAndEventAtAfter(
            USER_ID, after, pageable
        );
    }

    @Test
    void getFoodLogsUsesUnboundedFilterIncludingDeleted() {
        Pageable pageable = logPageable();
        when(foodLogRepository.findByUserId(USER_ID, pageable)).thenReturn(List.of());

        List<FoodLog> result = logService.getFoodLogs(
            USER_ID, PAGE, LIMIT, null, null, true
        );

        assertTrue(result.isEmpty());
        verify(foodLogRepository).findByUserId(USER_ID, pageable);
    }

    @Test
    void getFoodLogsUsesUnboundedFilterExcludingDeleted() {
        Pageable pageable = logPageable();
        when(foodLogRepository.findByUserIdAndDeletedAtIsNull(USER_ID, pageable))
            .thenReturn(List.of());

        List<FoodLog> result = logService.getFoodLogs(
            USER_ID, PAGE, LIMIT, null, null, false
        );

        assertTrue(result.isEmpty());
        verify(foodLogRepository).findByUserIdAndDeletedAtIsNull(USER_ID, pageable);
    }

    @Test
    void getActivityLogsUsesSharedFilteringWithActivityRepository() {
        Pageable pageable = logPageable();
        ActivityLog log = new ActivityLog();
        when(activityLogRepository.findByUserIdAndDeletedAtIsNull(USER_ID, pageable))
            .thenReturn(List.of(log));

        List<ActivityLog> result = logService.getActivityLogs(
            USER_ID, PAGE, LIMIT, null, null, false
        );

        assertEquals(List.of(log), result);
        verify(userService).requireUser(USER_ID);
        verify(activityLogRepository).findByUserIdAndDeletedAtIsNull(USER_ID, pageable);
    }

    @Test
    void deleteFoodLogSoftDeletesActiveLog() {
        User user = new User();
        user.setId(USER_ID);
        FoodLog log = new FoodLog();
        log.setUser(user);
        log.setEventAt(LocalDateTime.now().minusHours(1));
        when(foodLogRepository.findByIdAndUserId(LOG_ID, USER_ID)).thenReturn(Optional.of(log));
        LocalDateTime startedAt = LocalDateTime.now();

        logService.deleteFoodLog(USER_ID, LOG_ID);

        assertFalse(log.getDeletedAt().isBefore(startedAt));
        assertFalse(log.getDeletedAt().isAfter(LocalDateTime.now()));
        verify(foodLogRepository, never()).save(any());
        verify(xpService).updateNutritionBonus(user, log.getEventAt().toLocalDate());
    }

    @Test
    void deleteFoodLogLeavesAlreadyDeletedTimestampUnchanged() {
        FoodLog log = new FoodLog();
        LocalDateTime originalDeletedAt = LocalDateTime.now().minusDays(1);
        log.setDeletedAt(originalDeletedAt);
        when(foodLogRepository.findByIdAndUserId(LOG_ID, USER_ID)).thenReturn(Optional.of(log));

        logService.deleteFoodLog(USER_ID, LOG_ID);

        assertSame(originalDeletedAt, log.getDeletedAt());
        verify(foodLogRepository, never()).save(any());
        verifyNoInteractions(xpService);
    }

    @Test
    void deleteFoodLogRejectsMissingOrUnownedLog() {
        when(foodLogRepository.findByIdAndUserId(LOG_ID, USER_ID)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> logService.deleteFoodLog(USER_ID, LOG_ID)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verifyNoInteractions(xpService);
    }

    @Test
    void deleteActivityLogSoftDeletesActiveLog() {
        User user = new User();
        user.setId(USER_ID);
        ActivityLog log = new ActivityLog();
        log.setUser(user);
        log.setEventAt(LocalDateTime.now().minusHours(1));
        when(activityLogRepository.findByIdAndUserId(LOG_ID, USER_ID))
            .thenReturn(Optional.of(log));
        LocalDateTime startedAt = LocalDateTime.now();

        logService.deleteActivityLog(USER_ID, LOG_ID);

        assertFalse(log.getDeletedAt().isBefore(startedAt));
        assertFalse(log.getDeletedAt().isAfter(LocalDateTime.now()));
        verify(activityLogRepository, never()).save(any());
        verify(xpService).updateActivityXp(user, log.getEventAt().toLocalDate());
    }

    @Test
    void deleteActivityLogLeavesAlreadyDeletedTimestampUnchanged() {
        ActivityLog log = new ActivityLog();
        LocalDateTime originalDeletedAt = LocalDateTime.now().minusDays(1);
        log.setDeletedAt(originalDeletedAt);
        when(activityLogRepository.findByIdAndUserId(LOG_ID, USER_ID))
            .thenReturn(Optional.of(log));

        logService.deleteActivityLog(USER_ID, LOG_ID);

        assertSame(originalDeletedAt, log.getDeletedAt());
        verify(activityLogRepository, never()).save(any());
        verifyNoInteractions(xpService);
    }

    @Test
    void deleteActivityLogRejectsMissingOrUnownedLog() {
        when(activityLogRepository.findByIdAndUserId(LOG_ID, USER_ID))
            .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class,
            () -> logService.deleteActivityLog(USER_ID, LOG_ID)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verifyNoInteractions(xpService);
    }

    private FoodLogRequest foodRequest(
            LocalDateTime eventAt,
            List<FoodLogItemRequest> items) {
        return new FoodLogRequest(eventAt, null, items);
    }

    private FoodLogItemRequest foodItem(
            Long foodId,
            String name,
            NutritionSource source) {
        return new FoodLogItemRequest(
            foodId,
            name,
            100.0,
            200.0,
            10.0,
            20.0,
            5.0,
            source
        );
    }

    private ActivityLogRequest activityRequest(LocalDateTime eventAt) {
        return new ActivityLogRequest(
            REFERENCE_ID,
            30.0,
            15.0,
            120.0,
            "Test activity",
            eventAt
        );
    }

    private Pageable logPageable() {
        return PageRequest.of(
            PAGE,
            LIMIT,
            Sort.by(Sort.Direction.DESC, "eventAt")
        );
    }
}
