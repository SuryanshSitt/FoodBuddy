package com.example.foodbuddy.dto;

import com.example.foodbuddy.models.IngredientUnit;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class StockDtos {
    private StockDtos() {}

    public record Receipt(@NotNull @Positive Long ingredientId,
                          @NotNull @DecimalMin("0.001") @Digits(integer = 13, fraction = 3) BigDecimal quantity,
                          @NotNull LocalDate receivedOn, LocalDate expiresOn) {}

    public record Batch(Long id, Long ingredientId, String ingredientName, IngredientUnit unit,
                        String remainingQty, LocalDate receivedOn, LocalDate expiresOn, boolean expired) {}

    public record Summary(Long ingredientId, String ingredientName, IngredientUnit unit, String totalQty, String usableQty) {}

    public record StockPage<T>(List<T> items, int page, int totalPages, long totalElements, LocalDate businessDate) {}
}
