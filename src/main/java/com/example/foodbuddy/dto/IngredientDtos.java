package com.example.foodbuddy.dto;

import com.example.foodbuddy.models.IngredientUnit;
import com.example.foodbuddy.models.QuantityUnit;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;
import java.time.LocalDate;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class IngredientDtos {
    private IngredientDtos() {}

    public record Create(@NotBlank @Size(max = 100) String name,
                         @NotNull IngredientUnit unit,
                         @DecimalMin("0") @Digits(integer = 13, fraction = 6) BigDecimal initialQuantity,
                         QuantityUnit quantityUnit, LocalDate receivedOn, LocalDate expiresOn,
                         @Size(max = 180) String description) {}

    public record Details(Long id, String name, IngredientUnit unit,
                          @JsonInclude(JsonInclude.Include.NON_NULL) String description) {}
}
