package com.example.foodbuddy.models;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "ingredients", uniqueConstraints = @UniqueConstraint(
        name = "uk_ingredient_household_name", columnNames = {"household_id", "normalized_name"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Ingredient {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_id", nullable = false)
    private Household household;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "normalized_name", nullable = false, length = 100)
    private String normalizedName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IngredientUnit unit;

    @Column(length = 180)
    private String description;

    public Ingredient(Household household, String name, String normalizedName, IngredientUnit unit) {
        this(household, name, normalizedName, unit, null);
    }

    public Ingredient(Household household, String name, String normalizedName, IngredientUnit unit, String description) {
        this.household = household;
        this.name = name;
        this.normalizedName = normalizedName;
        this.unit = unit;
        this.description = description;
    }
}
