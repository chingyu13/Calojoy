package com.caljoy.model;

import java.time.LocalDateTime;

import com.caljoy.model.id.NutritionTargetId;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "user_nutrition_target")
@IdClass(NutritionTargetId.class)
public class NutritionTarget {

    @Id
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @ManyToOne(optional = false)
    @JoinColumn(
        name = "user_id",
        nullable = false,
        insertable = false,
        updatable = false,
        foreignKey = @ForeignKey(name = "fk_nutrition_target_user")
    )
    private User user;

    @Id
    @Column(name = "calculated_at", nullable = false)
    private LocalDateTime calculatedAt;

    @Column(
        name = "weekly_calorie_burn_target_kcal",
        nullable = false
    )
    private Double weeklyCalorieBurnTargetKcal;

    @Column(
        name = "daily_calorie_intake_target_kcal",
        nullable = false
    )
    private Double dailyCalorieIntakeTargetKcal;

    @Column(name = "daily_protein_g", nullable = false)
    private Double dailyProteinG;

    @Column(name = "daily_carbs_g", nullable = false)
    private Double dailyCarbsG;

    @Column(name = "daily_fat_g", nullable = false)
    private Double dailyFatG;
}
