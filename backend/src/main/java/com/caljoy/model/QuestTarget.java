package com.caljoy.model;

import java.time.LocalDateTime;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

// One user a quest was sent to; completed_at is set when they claim it
@Getter
@Setter
@Entity
@Table(name = "quest_target")
public class QuestTarget {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "quest_target_id")
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "quest_id", nullable = false)
    private Quest quest;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;
}
