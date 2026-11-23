package com.caljoy.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.caljoy.model.enums.XpSourceType;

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

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.SourceType;

@Getter
@Setter
@Entity
@Table(name = "xp_transaction")
public class XpTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "xp_transaction_id")
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 30)
    private XpSourceType sourceType;

    @ManyToOne
    @JoinColumn(name = "activity_log_id")
    private ActivityLog activityLog;

    @ManyToOne
    @JoinColumn(name = "food_log_id")
    private FoodLog foodLog;

    @Column(name = "points", nullable = false)
    private Double points;

    @Column(name = "event_date", nullable = false)
    private LocalDate eventDate;

    @CreationTimestamp(source = SourceType.DB)
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
