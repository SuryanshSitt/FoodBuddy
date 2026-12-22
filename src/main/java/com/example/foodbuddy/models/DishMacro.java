package com.example.foodbuddy.models;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;

@Entity
@Table(name = "dish_macro")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DishMacro {
    @Id
    private Long recipeId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipe_id")
    private Recipe recipe;

    @Column(precision = 16, scale = 3)
    private BigDecimal protein;
    @Column(precision = 16, scale = 3)
    private BigDecimal carbohydrate;
    @Column(precision = 16, scale = 3)
    private BigDecimal fat;
    @Column(nullable = false)
    private boolean needsReview;

    public DishMacro(Recipe recipe, BigDecimal protein, BigDecimal carbohydrate, BigDecimal fat) {
        this.recipe = recipe;
        this.protein = protein;
        this.carbohydrate = carbohydrate;
        this.fat = fat;
    }

    public void requireReview() {
        needsReview = true;
    }
}
