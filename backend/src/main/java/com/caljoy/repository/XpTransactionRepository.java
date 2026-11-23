package com.caljoy.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.caljoy.model.XpTransaction;
import com.caljoy.model.enums.XpSourceType;

public interface XpTransactionRepository
        extends JpaRepository<XpTransaction, Long> {

    List<XpTransaction> findByUserIdOrderByCreatedAtDesc(
            Long userId
    );

    List<XpTransaction> findByUserIdAndEventDate(
            Long userId,
            LocalDate eventDate
    );

    Optional<XpTransaction> findByUserIdAndEventDateAndSourceType(
            Long userId,
            LocalDate eventDate,
            XpSourceType sourceType
    );

    @Query("""
        SELECT x.user.id AS userId, SUM(x.points) AS points
        FROM XpTransaction x
        WHERE x.user.id IN :userIds
          AND x.eventDate >= :startDate
          AND x.eventDate < :endDate
          AND x.sourceType <>
            com.caljoy.model.enums.XpSourceType.STREAK_CHALLENGE_BONUS
        GROUP BY x.user.id
        """)
    List<UserPoints> sumWeeklyPointsByUserIds(
        @Param("userIds") Collection<Long> userIds,
        @Param("startDate") LocalDate startDate,
        @Param("endDate") LocalDate endDate
    );

    interface UserPoints {
        Long getUserId();

        Double getPoints();
    }
}
