package com.caljoy.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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
import com.caljoy.repository.ActivityLogRepository;
import com.caljoy.repository.ActivityReferenceRepository;
import com.caljoy.repository.FoodLogRepository;
import com.caljoy.repository.FoodReferenceRepository;
import com.caljoy.repository.LogRepository;

@Service
public class LogService {

    private final FoodLogRepository foodLogRepository;
    private final FoodReferenceRepository foodReferenceRepository;

    private final ActivityLogRepository activityLogRepository;
    private final ActivityReferenceRepository activityReferenceRepository;

    private final UserService userService;
    private final XpService xpService;

    private final StreakChallengeService streakChallengeService;

    public LogService(
            FoodLogRepository foodLogRepository,
            FoodReferenceRepository foodReferenceRepository,
            ActivityLogRepository activityLogRepository,
            ActivityReferenceRepository activityReferenceRepository,
            UserService userService,
            XpService xpService,
            StreakChallengeService streakChallengeService) {

        this.foodLogRepository = foodLogRepository;
        this.foodReferenceRepository = foodReferenceRepository;

        this.activityLogRepository = activityLogRepository;
        this.activityReferenceRepository = activityReferenceRepository;

        this.userService = userService;
        this.xpService = xpService;
        this.streakChallengeService = streakChallengeService;
    }

    private void validateFoodItems(FoodLogRequest request) {
        if (request.foodLogItems() == null || request.foodLogItems().isEmpty()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "At least one food item is required."
            );
        }
    }

    private void applyFoodLogRequest(
        FoodLog foodLog,
        FoodLogRequest request) {

    foodLog.setEventAt(request.eventAt());

    foodLog.getItems().clear();

    for (FoodLogItemRequest itemRequest : request.foodLogItems()) {

        FoodReference foodReference = null;

        if (itemRequest.foodId() != null) {
            foodReference = foodReferenceRepository
                .findById(itemRequest.foodId())
                .orElseThrow(() ->
                    new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Food reference not found."
                    )
                );
        }

        FoodLogItem item = new FoodLogItem();
        item.setFoodReference(foodReference);
        item.setFoodName(itemRequest.foodName());
        item.setWeightG(itemRequest.weightG());
        item.setCalories(itemRequest.calories());
        item.setProteinG(itemRequest.proteinG());
        item.setCarbsG(itemRequest.carbsG());
        item.setFatG(itemRequest.fatG());
        item.setNutritionSource(itemRequest.nutritionSource());

        foodLog.getItems().add(item);
        }
    }

    @Transactional
    public FoodLog createFoodLog(
            Long userId,
            FoodLogRequest request) {

        validateEventAt(request.eventAt(), "Food log");
        validateFoodItems(request);

        User user = userService.requireUser(userId);

        FoodLog foodLog = new FoodLog();
        foodLog.setUser(user);

        applyFoodLogRequest(foodLog, request);

        FoodLog savedFoodLog = foodLogRepository.save(foodLog);

        xpService.updateNutritionBonus(user, savedFoodLog.getEventAt().toLocalDate());

        streakChallengeService.updateStreak(userId);

        return savedFoodLog;
    }

    @Transactional
    public FoodLog updateFoodLog(
            Long userId,
            Long foodLogId,
            FoodLogRequest request) {

        validateEventAt(request.eventAt(), "Food log");

        FoodLog foodLog = foodLogRepository
            .findByIdAndUserId(
                foodLogId,
                userId
            )
            .orElseThrow(() ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Food log not found."
                )
            );

        requireNotDeleted(foodLog.getDeletedAt());
        requireEditable(foodLog.getEventAt());
        validateFoodItems(request);

        LocalDate oldDay = foodLog.getEventAt().toLocalDate();

        applyFoodLogRequest(foodLog, request);

        // The time may have moved to another day, so update both days
        xpService.updateNutritionBonus(foodLog.getUser(), oldDay);
        xpService.updateNutritionBonus(foodLog.getUser(), foodLog.getEventAt().toLocalDate());

        return foodLog;
    }

    @Transactional(readOnly = true)
    public FoodLog getFoodLog(
            Long userId,
            Long foodLogId) {

        return foodLogRepository
            .findByIdAndUserId(foodLogId, userId)
            .orElseThrow(() ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Food log not found."
                )
            );
    }

    @Transactional(readOnly = true)
    public List<FoodLog> getFoodLogs(
            Long userId,
            int page,
            int limit,
            LocalDateTime before,
            LocalDateTime after,
            boolean showDeleted) {

        userService.requireUser(userId);

        Pageable pageable = createLogPageable(page, limit);

        return findLogs(
            foodLogRepository,
            userId,
            pageable,
            before,
            after,
            showDeleted
        );
    }

    private void applyActivityLogRequest(
            ActivityLog activityLog,
            ActivityLogRequest request) {

        ActivityReference activityReference =
            activityReferenceRepository
                .findById(request.activityId())
                .orElseThrow(() ->
                    new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Activity reference not found."
                    )
                );

        activityLog.setActivityReference(activityReference);
        activityLog.setDetail1Value(request.detail1Value());
        activityLog.setDetail2Value(request.detail2Value());
        activityLog.setCaloriesBurned(request.caloriesBurned());
        activityLog.setNotes(request.notes());
        activityLog.setEventAt(request.eventAt());
    }

    // The same activity can't be logged twice at the same time (docs 4).
    // An edit may keep its own time, so the log being edited is skipped.
    private void rejectDuplicateActivity(
            Long userId,
            Long activityLogId,
            ActivityLogRequest request) {

        boolean duplicate = activityLogRepository
            .findByUserIdAndActivityReferenceIdAndEventAtAndDeletedAtIsNull(
                userId,
                request.activityId(),
                request.eventAt()
            )
            .stream()
            .anyMatch(existing -> !existing.getId().equals(activityLogId));

        if (duplicate) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "This activity is already logged at that time. Edit the existing entry instead."
            );
        }
    }

    @Transactional
    public ActivityLog createActivityLog(
            Long userId,
            ActivityLogRequest request) {

        validateEventAt(request.eventAt(), "Activity log");

        User user = userService.requireUser(userId);

        rejectDuplicateActivity(userId, null, request);

        ActivityLog activityLog = new ActivityLog();
        activityLog.setUser(user);

        applyActivityLogRequest(activityLog, request);

        ActivityLog savedActivityLog = activityLogRepository.save(activityLog);

        xpService.updateActivityXp(user, savedActivityLog.getEventAt().toLocalDate());

        streakChallengeService.updateStreak(userId);


        return savedActivityLog;
    }

    @Transactional
    public ActivityLog updateActivityLog(
            Long userId,
            Long activityLogId,
            ActivityLogRequest request) {

        validateEventAt(request.eventAt(), "Activity log");

        ActivityLog activityLog = activityLogRepository
            .findByIdAndUserId(
                activityLogId,
                userId
            )
            .orElseThrow(() ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Activity log not found."
                )
            );

        requireNotDeleted(activityLog.getDeletedAt());
        requireEditable(activityLog.getEventAt());
        rejectDuplicateActivity(userId, activityLogId, request);

        LocalDate oldDay = activityLog.getEventAt().toLocalDate();

        applyActivityLogRequest(activityLog, request);

        // The time may have moved to another day, so update both days
        xpService.updateActivityXp(activityLog.getUser(), oldDay);
        xpService.updateActivityXp(activityLog.getUser(), activityLog.getEventAt().toLocalDate());

        return activityLog;
    }

    @Transactional(readOnly = true)
    public ActivityLog getActivityLog(
            Long userId,
            Long activityLogId) {

        return activityLogRepository
            .findByIdAndUserId(activityLogId, userId)
            .orElseThrow(() ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Activity log not found."
                )
            );
    }

    @Transactional(readOnly = true)
    public List<ActivityLog> getActivityLogs(
            Long userId,
            int page,
            int limit,
            LocalDateTime before,
            LocalDateTime after,
            boolean showDeleted) {

        userService.requireUser(userId);

        Pageable pageable = createLogPageable(page, limit);

        return findLogs(
            activityLogRepository,
            userId,
            pageable,
            before,
            after,
            showDeleted
        );
    }

    private <T> List<T> findLogs(
        LogRepository<T, ?> repository,
        Long userId,
        Pageable pageable,
        LocalDateTime before,
        LocalDateTime after,
        boolean showDeleted) {

        if (before != null && after != null) {

            if (showDeleted) {
                return repository.findByUserIdAndEventAtBetween(
                    userId,
                    after,
                    before,
                    pageable
                );
            }

            return repository.findByUserIdAndDeletedAtIsNullAndEventAtBetween(
                userId,
                after,
                before,
                pageable
            );
        }

        if (before != null) {

            if (showDeleted) {
                return repository.findByUserIdAndEventAtBefore(
                    userId,
                    before,
                    pageable
                );
            }

            return repository.findByUserIdAndDeletedAtIsNullAndEventAtBefore(
                userId,
                before,
                pageable
            );
        }

        if (after != null) {

            if (showDeleted) {
                return repository.findByUserIdAndEventAtAfter(
                    userId,
                    after,
                    pageable
                );
            }

            return repository.findByUserIdAndDeletedAtIsNullAndEventAtAfter(
                userId,
                after,
                pageable
            );
        }

        if (showDeleted) {
            return repository.findByUserId(
                userId,
                pageable
            );
        }

        return repository.findByUserIdAndDeletedAtIsNull(
            userId,
            pageable
        );
    }
    private Pageable createLogPageable(
            int page,
            int limit) {

        return PageRequest.of(
            page,
            limit,
            Sort.by(
                Sort.Direction.DESC,
                "eventAt"
            )
        );
    }

    private void validateEventAt(
            LocalDateTime eventAt,
            String logType) {

        LocalDateTime now = LocalDateTime.now();

        if (eventAt.isAfter(now)) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                logType + " event time cannot be in the future."
            );
        }

        if (eventAt.isBefore(now.minusDays(2))) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                logType + " event time cannot be more than 2 days in the past."
            );
        }
    }

    // A soft-deleted log stays readable for history but cannot be edited
    private void requireNotDeleted(
            LocalDateTime deletedAt) {

        if (deletedAt != null) {
            throw new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "This record has been deleted."
            );
        }
    }

    // A saved log can only be edited or deleted within 48 hours of its time
    private void requireEditable(
            LocalDateTime eventAt) {

        if (eventAt.isBefore(LocalDateTime.now().minusDays(2))) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "This record can no longer be edited."
            );
        }
    }

    @Transactional
    public void deleteFoodLog(
            Long userId,
            Long foodLogId) {

        FoodLog foodLog = foodLogRepository
            .findByIdAndUserId(foodLogId, userId)
            .orElseThrow(() ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Food log not found."
                )
            );

        if (foodLog.getDeletedAt() == null) {
            requireEditable(foodLog.getEventAt());

            foodLog.setDeletedAt(LocalDateTime.now());

            xpService.updateNutritionBonus(foodLog.getUser(), foodLog.getEventAt().toLocalDate());
        }
        
    }

    @Transactional
    public void deleteActivityLog(
            Long userId,
            Long activityLogId) {

        ActivityLog activityLog = activityLogRepository
            .findByIdAndUserId(
                activityLogId,
                userId
            )
            .orElseThrow(() ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Activity log not found."
                )
            );

        if (activityLog.getDeletedAt() == null) {
            requireEditable(activityLog.getEventAt());

            activityLog.setDeletedAt(LocalDateTime.now());

            xpService.updateActivityXp(activityLog.getUser(), activityLog.getEventAt().toLocalDate());
        }
        
    }
}
