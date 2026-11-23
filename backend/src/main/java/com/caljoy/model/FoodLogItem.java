package com.caljoy.model;

import com.caljoy.model.enums.NutritionSource;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "food_log_item")
public class FoodLogItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "food_log_item_id")
    private Long id;

    @ManyToOne
    @JoinColumn(name = "food_id")
    private FoodReference foodReference;

    @Column(name = "food_name", nullable = false, length = 150)
    private String foodName;

    @Column(name = "weight_g", nullable = false)
    private Double weightG;

    @Column(name = "calories", nullable = false)
    private Double calories;

    @Column(name = "protein_g", nullable = false)
    private Double proteinG;

    @Column(name = "carbs_g", nullable = false)
    private Double carbsG;

    @Column(name = "fat_g", nullable = false)
    private Double fatG;

    @Enumerated(EnumType.STRING)
    @Column(name = "nutrition_source", nullable = false, length = 50)
    private NutritionSource nutritionSource;
}
