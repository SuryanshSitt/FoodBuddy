package com.example.foodbuddy.dto;

import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class GoalDtos {
    private GoalDtos() {}

    public record ProfileRequest(@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                 @Size(max = 100) String timezone) {}

    public record Update(@NotNull LocalDate effectiveDate,
                         @DecimalMin("0.001") @Digits(integer = 13, fraction = 3) BigDecimal protein,
                         @DecimalMin("0.001") @Digits(integer = 13, fraction = 3) BigDecimal carbohydrate,
                         @DecimalMin("0.001") @Digits(integer = 13, fraction = 3) BigDecimal fat,
                         @Size(max = 100) String timezone) {}

    public record GoalSet(LocalDate effectiveDate, MacroDtos.Totals targets) {}

    public record Profile(Long id, String email, LocalDate today, LocalDate date, GoalSet goals,
                          List<GoalSet> goalHistory) {}

    public enum Status { UNSET, REMAINING, MET, EXCEEDED }

    public record NutrientProgress(String consumed, String target, String percentage, String remaining,
                                   String above, Status status) {}

    public record Progress(LocalDate effectiveDate, NutrientProgress protein, NutrientProgress carbohydrate,
                           NutrientProgress fat) {}
}
