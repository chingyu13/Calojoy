package com.caljoy.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import com.caljoy.model.QuestTarget;

import jakarta.persistence.LockModeType;

public interface QuestTargetRepository extends JpaRepository<QuestTarget, Long> {

    List<QuestTarget> findByUserIdAndCompletedAtIsNullAndQuestExpiresAtAfter(
        Long userId,
        LocalDateTime now
    );

    // Claiming locks the row, so a second simultaneous claim waits for the first
    // and then sees completed_at already set (one XP award per target).
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<QuestTarget> findByQuestIdAndUserId(Long questId, Long userId);

    long countByQuestId(Long questId);

    long countByQuestIdAndCompletedAtIsNotNull(Long questId);
}
