package com.caljoy.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.caljoy.model.ActivityLog;

public interface ActivityLogRepository
        extends LogRepository<ActivityLog, Long> {

    // Same activity at the same time: used to reject duplicate logs
    List<ActivityLog> findByUserIdAndActivityReferenceIdAndEventAtAndDeletedAtIsNull(
        Long userId,
        Long activityId,
        LocalDateTime eventAt
    );

    // Newest first; used for the friends' activity feed
    @Query("""
        SELECT a
        FROM ActivityLog a
        JOIN FETCH a.user
        JOIN FETCH a.activityReference
        WHERE a.user.id IN :userIds
          AND a.deletedAt IS NULL
          AND a.createdAt >= :since
        ORDER BY a.createdAt DESC
        """)
    List<ActivityLog> findRecentByUserIds(
        @Param("userIds") Collection<Long> userIds,
        @Param("since") LocalDateTime since,
        Pageable pageable
    );

    // Walk quests: a walking log of at least `minutes`, added inside the quest window
    boolean existsByUserIdAndActivityReferenceActivityNameAndDetail2ValueGreaterThanEqualAndCreatedAtBetweenAndDeletedAtIsNull(
        Long userId,
        String activityName,
        Double minutes,
        LocalDateTime from,
        LocalDateTime to
    );
}
