package com.example.foodbuddy.dto;

import com.example.foodbuddy.models.IngredientUnit;
import com.example.foodbuddy.models.StockMovementKind;
import com.example.foodbuddy.models.QuantityUnit;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.util.List;

public final class StockDtos {
    private StockDtos() {}

    public record Receipt(@NotNull @Positive Long ingredientId,
                          @NotNull @DecimalMin("0.000001") @Digits(integer = 13, fraction = 6) BigDecimal quantity,
                          @NotNull LocalDate receivedOn, LocalDate expiresOn, QuantityUnit quantityUnit) {}

    public record Correction(@NotNull @DecimalMin("0") @Digits(integer = 13, fraction = 3) BigDecimal balance,
                             @NotNull @DecimalMin("0") @Digits(integer = 13, fraction = 3) BigDecimal expectedBalance,
                             @NotBlank @Size(max = 255) String reason) {}

    public record Discard(@NotNull @DecimalMin("0.001") @Digits(integer = 13, fraction = 3) BigDecimal quantity,
                          @NotBlank @Size(max = 255) String reason) {}

    public record DateEdit(@NotNull LocalDate receivedOn, LocalDate expiresOn,
                           @NotNull LocalDate expectedReceivedOn, LocalDate expectedExpiresOn,
                           @NotBlank @Size(max = 255) String reason) {}

    public record Batch(Long id, Long ingredientId, String ingredientName, IngredientUnit unit,
                        String remainingQty, LocalDate receivedOn, LocalDate expiresOn, boolean expired) {}

    public record Summary(Long ingredientId, String ingredientName, IngredientUnit unit, String totalQty, String usableQty) {}

    public record DateChange(LocalDate receivedBefore, LocalDate expiryBefore, LocalDate receivedAfter, LocalDate expiryAfter) {}

    public record Movement(Long id, Long batchId, String ingredientName, IngredientUnit unit, StockMovementKind kind,
                           String deltaQty, String reason, String actorEmail, Instant createdAt, DateChange dateChange) {}

    public record StockPage<T>(List<T> items, int page, int totalPages, long totalElements, LocalDate businessDate) {}
}
