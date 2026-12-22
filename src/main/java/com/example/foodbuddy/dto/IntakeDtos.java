package com.example.foodbuddy.dto;

import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class IntakeDtos {
    private IntakeDtos() {}

    public record Create(@NotNull @Positive Long recipeId,
                         @NotNull @DecimalMin("1") @DecimalMax("9223372036854775807") @Digits(integer = 19, fraction = 0)
                         BigDecimal expectedRecipeRevision,
                         @NotNull @DecimalMin("0.001") @Digits(integer = 13, fraction = 3) BigDecimal portions,
                         @NotNull LocalDate consumptionDate) {}

    public record Update(@NotNull @DecimalMin("0.001") @Digits(integer = 13, fraction = 3) BigDecimal portions,
                         @NotNull LocalDate consumptionDate, @Size(max = 100) String timezone,
                         @NotNull @DecimalMin("1") @DecimalMax("9223372036854775807") @Digits(integer = 19, fraction = 0)
                         BigDecimal expectedRevision) {}

    public record DayRequest(@NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {}

    public record Delete(@NotNull @Positive Long expectedRevision) {}

    public record Entry(Long id, Long recipeId, long recipeRevision, String dishName, int baseServings, String portions,
                        LocalDate consumptionDate, long revision, MacroDtos.Totals snapshotBaseTotals,
                        MacroDtos.Totals perServing, MacroDtos.Totals totals) {}

    public record Day(LocalDate date, List<Entry> entries, MacroDtos.Totals totals, GoalDtos.Progress progress) {}
}
