package com.caljoy.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.SourceType;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "activity_reference")
public class ActivityReference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "activity_id")
    private Long id;

    @Column(name = "activity_name", nullable = false, unique = true, length = 100)
    private String activityName;

    @Column(name = "detail1_name", nullable = false)
    private String detail1Name;

    @Column(name = "detail1_unit", nullable = false)
    private String detail1Unit;

    @Column(name = "detail1_point_per_unit", nullable = false)
    private Double detail1PointPerUnit;

    @Column(name = "detail1_max_scored_value", nullable = false)
    private Double detail1MaxScoredValue;

    @Column(name = "detail2_name")
    private String detail2Name;

    @Column(name = "detail2_unit")
    private String detail2Unit;

    @Column(name = "detail2_point_per_unit", nullable = false)
    private Double detail2PointPerUnit;

    @Column(name = "detail2_max_scored_value", nullable = false)
    private Double detail2MaxScoredValue;

    @CreationTimestamp(source = SourceType.DB)
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp(source = SourceType.DB)
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
