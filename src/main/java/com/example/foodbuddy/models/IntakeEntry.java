package com.example.foodbuddy.models;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "intake_entries",
        indexes = @Index(name = "idx_intake_profile_date", columnList = "profile_id, consumption_date"),
        check = @CheckConstraint(name = "ck_intake_positive_portions", constraint = "portions > 0 and base_servings > 0"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IntakeEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "profile_id", nullable = false)
    private Profile profile;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipe_id", nullable = false)
    private Recipe recipe;

    @Column(nullable = false, updatable = false, length = 200)
    private String dishName;

    @Column(nullable = false, updatable = false)
    private long recipeRevision;

    @Column(name = "base_servings", nullable = false, updatable = false)
    private int baseServings;

    // These totals and baseServings are an exact per-serving nutrition snapshot.
    @Column(nullable = false, updatable = false, precision = 16, scale = 3)
    private BigDecimal baseProtein;
    @Column(nullable = false, updatable = false, precision = 16, scale = 3)
    private BigDecimal baseCarbohydrate;
    @Column(nullable = false, updatable = false, precision = 16, scale = 3)
    private BigDecimal baseFat;

    @Column(nullable = false, precision = 16, scale = 3)
    private BigDecimal portions;

    @Column(name = "consumption_date", nullable = false)
    private LocalDate consumptionDate;

    @Column(nullable = false)
    private long revision = 1;

    public IntakeEntry(Profile profile, Recipe recipe, DishMacro macro, BigDecimal portions, LocalDate date) {
        this.profile = profile;
        this.recipe = recipe;
        this.dishName = recipe.getTitle();
        this.recipeRevision = recipe.getRevision();
        this.baseServings = recipe.getBaseServings();
        this.baseProtein = macro.getProtein();
        this.baseCarbohydrate = macro.getCarbohydrate();
        this.baseFat = macro.getFat();
        this.portions = portions;
        this.consumptionDate = date;
    }

    public void correct(BigDecimal portions, LocalDate date) {
        this.portions = portions;
        this.consumptionDate = date;
        revision++;
    }
}
