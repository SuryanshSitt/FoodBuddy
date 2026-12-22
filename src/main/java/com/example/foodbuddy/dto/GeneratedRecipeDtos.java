package com.example.foodbuddy.dto;

import com.example.foodbuddy.models.IngredientUnit;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public final class GeneratedRecipeDtos {
    private GeneratedRecipeDtos() {}

    public record Request(@NotBlank @Size(max = 160) String dishName,
                          @NotNull @DecimalMin("1") @DecimalMax("50") @Digits(integer = 2, fraction = 0) BigDecimal baseServings) {}

    public record Line(@NotBlank @Size(max = 100) String name, @NotNull IngredientUnit unit,
                       @NotNull @DecimalMin("0.001") @Digits(integer = 13, fraction = 3) BigDecimal quantity) {}

    public record Macros(@NotNull @PositiveOrZero @Digits(integer = 13, fraction = 3) BigDecimal protein,
                         @NotNull @PositiveOrZero @Digits(integer = 13, fraction = 3) BigDecimal carbohydrate,
                         @NotNull @PositiveOrZero @Digits(integer = 13, fraction = 3) BigDecimal fat) {}

    public record Draft(@NotBlank @Size(max = 200) String title,
                        @NotNull @DecimalMin("1") @DecimalMax("50") @Digits(integer = 2, fraction = 0) BigDecimal baseServings,
                        @NotBlank @Size(max = 12000) String instructions,
                        @NotEmpty @Size(max = 30) List<@NotNull @Valid Line> ingredients,
                        @NotNull @Valid Macros macros) {}
}
