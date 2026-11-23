package com.caljoy.dto;

import java.util.Map;

public record AdminStatsResponse(
    long users,
    long usersWithProfile,
    // Added a food or activity log in the last 7 days
    long activeUsers,
    long activeGroups,
    Map<String, Long> friendships,
    long activityLogsToday,
    long activityLogsLast7Days,
    long foodLogsToday,
    long foodLogsLast7Days
) {}
