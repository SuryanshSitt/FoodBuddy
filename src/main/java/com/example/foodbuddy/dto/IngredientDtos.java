package com.example.foodbuddy.dto;

import com.example.foodbuddy.models.IngredientUnit;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class IngredientDtos {
    private IngredientDtos() {}

    public record Create(@NotBlank @Size(max = 100) String name,
                         @NotNull IngredientUnit unit) {}

    public record Details(Long id, String name, IngredientUnit unit) {}
}
