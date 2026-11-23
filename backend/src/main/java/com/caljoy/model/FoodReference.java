package com.caljoy.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.SourceType;
import org.hibernate.annotations.UpdateTimestamp;

@Getter
@Setter
@Entity
@Table(name = "food_reference")
public class FoodReference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "food_id")
    private Long id;

    @Column(name = "food_name", nullable = false, unique = true, length = 150)
    private String foodName;

    @Column(name = "kcal_per_100g", nullable = false)
    private Double kcalPer100g;

    @Column(name = "protein_g_per_100g", nullable = false)
    private Double proteinGPer100g;

    @Column(name = "carbs_g_per_100g", nullable = false)
    private Double carbsGPer100g;

    @Column(name = "fat_g_per_100g", nullable = false)
    private Double fatGPer100g;

    @Column(nullable = false, length = 50)
    private String source;

    @CreationTimestamp(source = SourceType.DB)
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp(source = SourceType.DB)
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
