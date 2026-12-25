package com.example.foodbuddy.models;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;

@Entity
@Table(name = "cooking_session_lines")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CookingSessionLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private CookingSession session;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id", nullable = false)
    private Ingredient ingredient;

    @Column(nullable = false, length = 100)
    private String ingredientName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IngredientUnit unit;

    // Totals can span many batches, each of which retains its NUMERIC(16,3) quantity.
    @Column(nullable = false, precision = 26, scale = 3)
    private BigDecimal requiredQuantity;

    @Column(nullable = false, precision = 35, scale = 3)
    private BigDecimal remainingUsableQuantity;

    public CookingSessionLine(CookingSession session, Ingredient ingredient, BigDecimal requiredQuantity,
                              BigDecimal remainingUsableQuantity) {
        this.session = session;
        this.ingredient = ingredient;
        this.ingredientName = ingredient.getName();
        this.unit = ingredient.getUnit();
        this.requiredQuantity = requiredQuantity;
        this.remainingUsableQuantity = remainingUsableQuantity;
    }
}
