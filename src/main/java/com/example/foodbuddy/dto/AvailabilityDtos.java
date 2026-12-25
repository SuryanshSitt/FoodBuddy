package com.example.foodbuddy.dto;

import com.example.foodbuddy.models.IngredientUnit;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import java.util.List;

public final class AvailabilityDtos {
    private AvailabilityDtos() {}

    public record Request(@NotNull @Positive Integer people) {}

    public record Deduction(Long batchId, LocalDate expiresOn, String quantity) {}

    public record IngredientRequirement(Long ingredientId, String ingredientName, IngredientUnit unit,
                                        String baseQuantity, String requiredQuantity, String usableQuantity,
                                        String missingQuantity, boolean compatible, List<Deduction> deductions) {}

    public record Preview(Long recipeId, long recipeRevision, int baseServings, int people, LocalDate asOfDate,
                          boolean readyToCook, Integer suggestedPeople, List<IngredientRequirement> ingredients) {}
}
