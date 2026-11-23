package com.caljoy.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.caljoy.model.CurrentGroup;

import jakarta.persistence.LockModeType;

public interface CurrentGroupRepository
        extends JpaRepository<CurrentGroup, Long> {

    @Query("""
        SELECT cg
        FROM CurrentGroup cg
        JOIN FETCH cg.user
        WHERE cg.userId = :userId
        """)
    Optional<CurrentGroup> findByUserId(@Param("userId") Long userId);

    @Query("""
        SELECT cg
        FROM CurrentGroup cg
        JOIN FETCH cg.user
        WHERE cg.groupId = :groupId
          AND cg.weekStartAt = :weekStartAt
        """)
    List<CurrentGroup> findMembersByGroupIdAndWeekStartAt(
        @Param("groupId") Long groupId,
        @Param("weekStartAt") LocalDateTime weekStartAt
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT cg FROM CurrentGroup cg")
    List<CurrentGroup> findAllForUpdate();
}
