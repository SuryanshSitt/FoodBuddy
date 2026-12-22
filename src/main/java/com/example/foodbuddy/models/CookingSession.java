package com.example.foodbuddy.models;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "cooking_sessions", uniqueConstraints = @UniqueConstraint(
        name = "uk_cooking_household_request", columnNames = {"household_id", "request_key"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CookingSession {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_id", nullable = false)
    private Household household;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipe_id", nullable = false)
    private Recipe recipe;

    @Column(nullable = false)
    private long recipeRevision;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false)
    private int people;

    @Column(name = "request_key", nullable = false, length = 100)
    private String requestKey;

    @Column(nullable = false, updatable = false)
    private Instant cookedAt;

    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL)
    @OrderBy("id ASC")
    private List<CookingSessionLine> lines = new ArrayList<>();

    public CookingSession(Household household, Recipe recipe, int people, String requestKey) {
        this.household = household;
        this.recipe = recipe;
        this.recipeRevision = recipe.getRevision();
        this.title = recipe.getTitle();
        this.people = people;
        this.requestKey = requestKey;
        this.cookedAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }

    public boolean matches(Long recipeId, long revision, int people) {
        return recipe.getId().equals(recipeId) && recipeRevision == revision && this.people == people;
    }

    public void addLine(Ingredient ingredient, BigDecimal requiredQuantity, BigDecimal remainingUsableQuantity) {
        lines.add(new CookingSessionLine(this, ingredient, requiredQuantity, remainingUsableQuantity));
    }
}
