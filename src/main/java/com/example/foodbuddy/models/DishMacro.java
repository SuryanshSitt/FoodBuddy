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

    // Nullable for profiles created before Slice 10, which were all Gemini estimates.
    private Boolean estimated;
    private Integer reviewedBaseServings;

    public DishMacro(Recipe recipe, BigDecimal protein, BigDecimal carbohydrate, BigDecimal fat, boolean estimated) {
        this.recipe = recipe;
        this.estimated = estimated;
        review(protein, carbohydrate, fat);
    }

    public void review(BigDecimal protein, BigDecimal carbohydrate, BigDecimal fat) {
        this.protein = protein;
        this.carbohydrate = carbohydrate;
        this.fat = fat;
        this.reviewedBaseServings = recipe.getBaseServings();
        this.needsReview = false;
    }

    public void requireReview() {
        if (!needsReview && reviewedBaseServings == null) {
            reviewedBaseServings = recipe.getBaseServings();
        }
        needsReview = true;
    }

    public boolean isEstimated() {
        return estimated == null || estimated;
    }

    public Integer getReviewedBaseServings() {
        if (reviewedBaseServings != null) return reviewedBaseServings;
        return needsReview ? null : recipe.getBaseServings();
    }

    public boolean isComplete() {
        return !needsReview && protein != null && carbohydrate != null && fat != null;
    }
}
