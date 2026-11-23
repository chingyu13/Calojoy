package com.caljoy.dto;

import java.time.LocalDateTime;

import com.caljoy.model.ActivityLog;

public record ActivityLogResponse(
    Long activityLogId,
    Long activityId,
    Double detail1Value,
    Double detail2Value,
    Double caloriesBurned,
    String notes,
    LocalDateTime eventAt,
    LocalDateTime createdAt,
    LocalDateTime updatedAt,
    LocalDateTime deletedAt
) {

    public static ActivityLogResponse from(ActivityLog activityLog) {
        return new ActivityLogResponse(
            activityLog.getId(),
            activityLog.getActivityReference().getId(),
            activityLog.getDetail1Value(),
            activityLog.getDetail2Value(),
            activityLog.getCaloriesBurned(),
            activityLog.getNotes(),
            activityLog.getEventAt(),
            activityLog.getCreatedAt(),
            activityLog.getUpdatedAt(),
            activityLog.getDeletedAt()
        );
    }
}