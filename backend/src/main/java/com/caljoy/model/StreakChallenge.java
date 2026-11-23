package com.caljoy.model;

import java.time.LocalDate;

import com.caljoy.model.enums.StreakChallengeStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "streak_challenge")
public class StreakChallenge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "streak_challenge_id")
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "started_at", nullable = false)
    private LocalDate startedAt;

    @Column(name = "app_last_active_date")
    private LocalDate appLastActiveDate;

    @Column(name = "app_streak_target", nullable = false)
    private Long appStreakTarget;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private StreakChallengeStatus status;

    @Column(name = "completed_at")
    private LocalDate completedAt;
}
