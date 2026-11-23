package com.caljoy.dto;

import java.time.LocalDateTime;

import com.caljoy.model.ActivityLog;

// One recent activity by an accepted friend, for the notifications feed.
public record FriendActivityResponse(
    Long activityLogId,
    FriendUserResponse friend,
    String activityName,
    Double detail1Value,
    String detail1Unit,
    Double caloriesBurned,
    LocalDateTime eventAt,
    LocalDateTime createdAt
) {
    public static FriendActivityResponse from(ActivityLog log) {
        return new FriendActivityResponse(
            log.getId(),
            FriendUserResponse.from(log.getUser()),
            log.getActivityReference().getActivityName(),
            log.getDetail1Value(),
            log.getActivityReference().getDetail1Unit(),
            log.getCaloriesBurned(),
            log.getEventAt(),
            log.getCreatedAt()
        );
    }
}
