package com.example.foodbuddy.models;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "recipe_suggestion_runs", uniqueConstraints = @UniqueConstraint(columnNames = {"household_id", "fingerprint"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecipeSuggestionRun {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_id", nullable = false)
    private Household household;

    @Column(nullable = false, length = 64)
    private String fingerprint;

    public RecipeSuggestionRun(Household household, String fingerprint) {
        this.household = household;
        this.fingerprint = fingerprint;
    }
}
