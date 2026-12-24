package com.example.foodbuddy.dto;

import com.example.foodbuddy.models.IngredientUnit;
import com.example.foodbuddy.models.RecipeDifficulty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

public final class RecipeDtos {
    private RecipeDtos() {}

    public record Line(@NotNull @Positive Long ingredientId,
                       @NotNull @DecimalMin("0.001") @Digits(integer = 13, fraction = 3) BigDecimal quantity) {}

    public record Create(@NotBlank @Size(max = 200) String title,
                         @NotNull @DecimalMin("1") @DecimalMax("2147483647") BigDecimal baseServings,
                         @Size(max = 12000) String instructions,
                         @NotEmpty List<@NotNull @Valid Line> ingredients) {}

    public record Update(@NotBlank @Size(max = 200) String title,
                         @NotNull @DecimalMin("1") @DecimalMax("2147483647") BigDecimal baseServings,
                         @Size(max = 12000) String instructions,
                         @NotEmpty List<@NotNull @Valid Line> ingredients,
                         @NotNull @Positive Long expectedRevision) {}

    public record Archive(@NotNull @Positive Long expectedRevision) {}

    public record LineDetails(Long ingredientId, String ingredientName, IngredientUnit unit, String quantity) {}

    public record Summary(Long id, String title, int baseServings, long revision, boolean archived,
                          Integer cookingMinutes, RecipeDifficulty difficulty) {}

    public record Details(Long id, String title, int baseServings, String instructions, long revision, boolean archived,
                          List<LineDetails> ingredients, MacroDetails macros, Integer cookingMinutes, RecipeDifficulty difficulty) {}

    public record MacroDetails(BigDecimal protein, BigDecimal carbohydrate, BigDecimal fat, boolean needsReview) {}

    public record Catalog(List<Summary> items, int page, int totalPages, long totalElements) {}
}
