package com.example.foodbuddy.services;

import com.example.foodbuddy.models.DishMacro;
import com.example.foodbuddy.models.IntakeEntry;
import com.example.foodbuddy.models.NutrientGoal;
import com.example.foodbuddy.models.Recipe;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.assertj.core.api.Assertions.assertThat;

class IntakeNutritionTests {
    @Test
    void combinesDifferentServingDenominatorsWithoutRoundingAtIntermediateSteps() {
        Recipe thirds = new Recipe(null, "Thirds", 3, null);
        DishMacro thirdsMacro = new DishMacro(thirds, new BigDecimal("0.1"), BigDecimal.ONE, BigDecimal.ZERO, false);
        IntakeEntry a = new IntakeEntry(null, thirds, thirdsMacro, BigDecimal.ONE, LocalDate.of(2026, 12, 22));
        Recipe sixths = new Recipe(null, "Sixths", 6, null);
        DishMacro sixthsMacro = new DishMacro(sixths, new BigDecimal("0.1"), BigDecimal.ONE, BigDecimal.ZERO, false);
        IntakeEntry b = new IntakeEntry(null, sixths, sixthsMacro, BigDecimal.ONE, LocalDate.of(2026, 12, 22));
        IntakeNutrition first = IntakeNutrition.from(a, a.getPortions());
        IntakeNutrition second = IntakeNutrition.from(b, b.getPortions());
        assertThat(first.display().protein()).isEqualTo("0.0");
        assertThat(second.display().protein()).isEqualTo("0.0");
        assertThat(first.add(second).display().protein()).isEqualTo("0.1");
        assertThat(first.add(second).display().carbohydrate()).isEqualTo("0.5");
        NutrientGoal goal = new NutrientGoal(null, LocalDate.of(2026, 12, 22), new BigDecimal("0.04"),
                new BigDecimal("0.5"), null);
        var progress = first.add(second).progress(goal);
        assertThat(progress.protein().consumed()).isEqualTo("0.1");
        assertThat(progress.protein().percentage()).isEqualTo("125.0");
        assertThat(progress.protein().status()).isEqualTo(com.example.foodbuddy.dto.GoalDtos.Status.EXCEEDED);
        assertThat(progress.carbohydrate().status()).isEqualTo(com.example.foodbuddy.dto.GoalDtos.Status.MET);
        assertThat(progress.fat().percentage()).isNull();
    }
}
