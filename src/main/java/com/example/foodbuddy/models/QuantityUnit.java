package com.example.foodbuddy.models;

import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public enum QuantityUnit {
    GRAM, KILOGRAM, MILLILITRE, PIECE;

    public static BigDecimal normalize(BigDecimal amount, QuantityUnit input, IngredientUnit base, boolean allowZero) {
        if (input == null) input = valueOf(base.name());
        if (input == KILOGRAM && base == IngredientUnit.GRAM) {
            amount = amount.movePointRight(3);
        } else if (!input.name().equals(base.name())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity unit must match the ingredient.");
        }
        amount = amount.stripTrailingZeros();
        if (amount.signum() < 0 || (!allowZero && amount.signum() == 0)
                || amount.scale() > 3 || amount.precision() - amount.scale() > 13
                || base.isFractionalPiece(amount)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid quantity with at most three decimal places in base units and whole pieces.");
        }
        return amount;
    }
}
