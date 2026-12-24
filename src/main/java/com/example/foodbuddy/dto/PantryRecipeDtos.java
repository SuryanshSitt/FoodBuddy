package com.example.foodbuddy.dto;

import com.example.foodbuddy.models.IngredientUnit;
import com.example.foodbuddy.models.RecipeDifficulty;
import com.example.foodbuddy.dto.RecipeDtos.Line;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public final class PantryRecipeDtos {
    private PantryRecipeDtos() {}

    public record PantryIngredient(Long ingredientId, String name, IngredientUnit unit, BigDecimal usableQuantity,
                                   @JsonInclude(JsonInclude.Include.NON_NULL) String description) {}
    public record Draft(@NotBlank @Size(max = 200) String title,
                        @NotNull @Min(1) @Max(50) Integer baseServings,
                        @NotBlank @Size(max = 12000) String instructions,
                        @NotNull @Min(1) @Max(1440) Integer cookingMinutes,
                        @NotNull RecipeDifficulty difficulty,
                        @NotEmpty @Size(max = 30) List<@NotNull @Valid Line> ingredients,
                        @NotNull @Valid GeneratedRecipeDtos.Macros macros) {}
    public record Drafts(@NotNull @Size(max = 5) List<@NotNull @Valid Draft> recipes) {}
    public record Result(String status, String message, List<RecipeDtos.Summary> recipes) {}
}
