package com.caljoy.model;

import java.time.LocalDateTime;

import com.caljoy.model.enums.QuestAction;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

// "Do X within N minutes, get P XP", sent from the admin panel
@Getter
@Setter
@Entity
@Table(name = "quest")
public class Quest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "quest_id")
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuestAction action;

    @Column(nullable = false)
    private Double points;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;
}
