package com.example.foodbuddy.models;

import java.math.BigDecimal;

public enum IngredientUnit {
    GRAM, MILLILITRE, PIECE;

    public boolean isFractionalPiece(BigDecimal quantity) {
        return this == PIECE && quantity.stripTrailingZeros().scale() > 0;
    }
}
