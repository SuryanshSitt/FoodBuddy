package com.example.foodbuddy.models;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "recipes", check = @CheckConstraint(name = "ck_recipe_positive_servings", constraint = "base_servings > 0"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Recipe {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_id", nullable = false)
    private Household household;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "base_servings", nullable = false)
    private int baseServings;

    @Column(length = 12000)
    private String instructions;

    @Column(nullable = false)
    private long revision = 1;

    @Column(nullable = false)
    private boolean archived;

    private Integer cookingMinutes;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private RecipeDifficulty difficulty;

    @Column(length = 64)
    private String suggestionFingerprint;

    @OneToMany(mappedBy = "recipe", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<RecipeIngredient> lines = new ArrayList<>();

    public Recipe(Household household, String title, int baseServings, String instructions) {
        this.household = household;
        this.title = title;
        this.baseServings = baseServings;
        this.instructions = instructions;
    }

    public void editDetails(String title, int baseServings, String instructions) {
        this.title = title;
        this.baseServings = baseServings;
        this.instructions = instructions;
        revision++;
    }

    public void addIngredient(Ingredient ingredient, BigDecimal quantity) {
        lines.add(new RecipeIngredient(this, ingredient, quantity));
    }

    public void nutritionUpdated() {
        revision++;
    }

    public void markSuggested(String fingerprint, int cookingMinutes, RecipeDifficulty difficulty) {
        this.suggestionFingerprint = fingerprint;
        this.cookingMinutes = cookingMinutes;
        this.difficulty = difficulty;
    }

    public void archive() {
        archived = true;
        revision++;
    }
}
