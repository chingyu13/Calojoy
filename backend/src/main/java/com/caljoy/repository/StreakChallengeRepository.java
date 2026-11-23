package com.caljoy.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.caljoy.model.StreakChallenge;
import com.caljoy.model.enums.StreakChallengeStatus;

public interface StreakChallengeRepository
        extends JpaRepository<StreakChallenge, Long> {

    Optional<StreakChallenge> findFirstByUser_IdAndStatusOrderByStartedAtDesc(
        Long userId,
        StreakChallengeStatus status
        );

        List<StreakChallenge> findByUser_IdOrderByStartedAtDesc(Long userId);
}