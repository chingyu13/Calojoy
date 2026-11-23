package com.caljoy.controller;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.caljoy.dto.ActivityLogRequest;
import com.caljoy.dto.ActivityLogResponse;
import com.caljoy.dto.FoodLogRequest;
import com.caljoy.dto.FoodLogResponse;
import com.caljoy.dto.LogResponse;
import com.caljoy.model.ActivityLog;
import com.caljoy.model.FoodLog;
import com.caljoy.model.User;
import com.caljoy.dto.enums.LogType;
import com.caljoy.service.LogService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/log")
public class LogController {

    private final LogService logService;

    public LogController(LogService logService) {
        this.logService = logService;
    }

    @PostMapping("/food")
    @ResponseStatus(HttpStatus.CREATED)
    public FoodLogResponse createFoodLog(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody FoodLogRequest request) {

        return FoodLogResponse.from(
            logService.createFoodLog(
                user.getId(),
                request
            )
        );
    }

    @GetMapping("/food/{id}")
    public FoodLogResponse getFoodLog(
            @AuthenticationPrincipal User user,
            @PathVariable Long id) {

        return FoodLogResponse.from(
            logService.getFoodLog(
                user.getId(),
                id
            )
        );
    }

    @GetMapping("/food")
    public List<FoodLogResponse> getFoodLogs(
            @AuthenticationPrincipal User user,
            @RequestParam int page,
            @RequestParam int limit,
            @RequestParam(required = false) LocalDateTime before,
            @RequestParam(required = false) LocalDateTime after,
            @RequestParam(
                name = "show_deleted",
                defaultValue = "false"
            ) boolean showDeleted) {

        return logService.getFoodLogs(
            user.getId(),
            page,
            limit,
            before,
            after,
            showDeleted
        ).stream()
            .map(FoodLogResponse::from)
            .toList();
    }

    @PostMapping("/activity")
    @ResponseStatus(HttpStatus.CREATED)
    public ActivityLogResponse createActivityLog(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody ActivityLogRequest request) {

        return ActivityLogResponse.from(
            logService.createActivityLog(
                user.getId(),
                request
            )
        );
    }

    @GetMapping("/activity/{id}")
    public ActivityLogResponse getActivityLog(
            @AuthenticationPrincipal User user,
            @PathVariable Long id) {

        return ActivityLogResponse.from(
            logService.getActivityLog(
                user.getId(),
                id
            )
        );
    }

    @GetMapping("/activity")
    public List<ActivityLogResponse> getActivityLogs(
            @AuthenticationPrincipal User user,
            @RequestParam int page,
            @RequestParam int limit,
            @RequestParam(required = false) LocalDateTime before,
            @RequestParam(required = false) LocalDateTime after,
            @RequestParam(
                name = "show_deleted",
                defaultValue = "false"
            ) boolean showDeleted) {

        return logService.getActivityLogs(
            user.getId(),
            page,
            limit,
            before,
            after,
            showDeleted
        ).stream()
            .map(ActivityLogResponse::from)
            .toList();
    }

    @GetMapping
    public List<LogResponse> getLogs(
            @AuthenticationPrincipal User user,
            @RequestParam int page,
            @RequestParam int limit,
            @RequestParam(required = false) LocalDateTime before,
            @RequestParam(required = false) LocalDateTime after,
            @RequestParam(
                name = "show_deleted",
                defaultValue = "false"
            ) boolean showDeleted) {

        List<FoodLog> foodLogs = logService.getFoodLogs(
            user.getId(),
            page,
            limit,
            before,
            after,
            showDeleted
        );

        List<ActivityLog> activityLogs = logService.getActivityLogs(
            user.getId(),
            page,
            limit,
            before,
            after,
            showDeleted
        );

        return Stream.concat(
                foodLogs.stream()
                    .map(foodLog -> new LogResponse(
                        LogType.FOOD,
                        FoodLogResponse.from(foodLog)
                    )),

                activityLogs.stream()
                    .map(activityLog -> new LogResponse(
                        LogType.ACTIVITY,
                        ActivityLogResponse.from(activityLog)
                    ))
            )
            .sorted(
                Comparator.comparing(
                    log -> getEventAt(log),
                    Comparator.reverseOrder()
                )
            )
            .toList();
    }

    private LocalDateTime getEventAt(LogResponse log) {

        if (log.log() instanceof FoodLogResponse foodLog) {
            return foodLog.eventAt();
        }

        ActivityLogResponse activityLog =
            (ActivityLogResponse) log.log();

        return activityLog.eventAt();
    }

    @DeleteMapping("/food/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteFoodLog(
            @AuthenticationPrincipal User user,
            @PathVariable Long id) {

        logService.deleteFoodLog(
            user.getId(),
            id
        );
    }

    @DeleteMapping("/activity/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteActivityLog(
            @AuthenticationPrincipal User user,
            @PathVariable Long id) {

        logService.deleteActivityLog(
            user.getId(),
            id
        );
    }

    @PutMapping("/food/{id}")
    public FoodLogResponse updateFoodLog(
            @AuthenticationPrincipal User user,
            @PathVariable Long id,
            @Valid @RequestBody FoodLogRequest request) {

        return FoodLogResponse.from(
            logService.updateFoodLog(
                user.getId(),
                id,
                request
            )
        );
    }

    @PutMapping("/activity/{id}")
    public ActivityLogResponse updateActivityLog(
            @AuthenticationPrincipal User user,
            @PathVariable Long id,
            @Valid @RequestBody ActivityLogRequest request) {

        return ActivityLogResponse.from(
            logService.updateActivityLog(
                user.getId(),
                id,
                request
            )
        );
    }
}