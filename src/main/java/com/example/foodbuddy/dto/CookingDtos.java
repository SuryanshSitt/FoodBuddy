package com.example.foodbuddy.dto;

import com.example.foodbuddy.models.IngredientUnit;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class CookingDtos {
    private CookingDtos() {}

    public record Request(@NotNull @DecimalMin("1") @DecimalMax("2147483647") @Digits(integer = 10, fraction = 0) BigDecimal people,
                          @NotNull @DecimalMin("1") @DecimalMax("9223372036854775807") @Digits(integer = 19, fraction = 0) BigDecimal expectedRevision,
                          @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,100}") String requestKey) {}

    public record Batch(Long batchId, LocalDate expiresOn, String consumedQuantity, String remainingQuantity) {}

    public record Line(Long ingredientId, String ingredientName, IngredientUnit unit, String consumedQuantity,
                       String remainingUsableQuantity, List<Batch> batches) {}

    public record Receipt(Long id, Long recipeId, long recipeRevision, String title, int people, Instant cookedAt,
                          List<Line> ingredients) {}
}
