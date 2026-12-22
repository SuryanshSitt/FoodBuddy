package com.example.foodbuddy.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public final class MacroDtos {
    private MacroDtos() {}

    public record Selection(@Positive Integer people) {}

    public record Update(@PositiveOrZero @Digits(integer = 13, fraction = 3) BigDecimal protein,
                         @PositiveOrZero @Digits(integer = 13, fraction = 3) BigDecimal carbohydrate,
                         @PositiveOrZero @Digits(integer = 13, fraction = 3) BigDecimal fat,
                         @NotNull @DecimalMin("1") @DecimalMax("9223372036854775807") @Digits(integer = 19, fraction = 0)
                         BigDecimal expectedRevision) {}

    public record Totals(String protein, String carbohydrate, String fat) {}

    public record Profile(Long recipeId, long recipeRevision, int baseServings, int people,
                          Integer reviewedBaseServings, boolean complete, boolean needsReview, boolean estimated,
                          Totals base, Totals baseDisplay, Totals perServing, Totals selected) {}
}
