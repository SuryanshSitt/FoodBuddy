package com.example.foodbuddy.services;

import com.example.foodbuddy.dto.MacroDtos;
import com.example.foodbuddy.dto.GoalDtos;
import com.example.foodbuddy.models.IntakeEntry;
import com.example.foodbuddy.models.NutrientGoal;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;

// Express gram totals as fractions with a common denominator to preserve repeating per-serving values.
record IntakeNutrition(BigInteger protein, BigInteger carbohydrate, BigInteger fat, BigInteger denominator) {
    IntakeNutrition {
        BigInteger divisor = denominator.gcd(protein).gcd(carbohydrate).gcd(fat);
        protein = protein.divide(divisor);
        carbohydrate = carbohydrate.divide(divisor);
        fat = fat.divide(divisor);
        denominator = denominator.divide(divisor);
    }

    static IntakeNutrition zero() {
        return new IntakeNutrition(BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO, BigInteger.ONE);
    }

    static IntakeNutrition from(IntakeEntry entry, BigDecimal portions) {
        BigInteger portionUnits = portions.setScale(3).unscaledValue();
        BigInteger denominator = BigInteger.valueOf(entry.getBaseServings()).multiply(BigInteger.valueOf(1_000_000));
        return new IntakeNutrition(entry.getBaseProtein().setScale(3).unscaledValue().multiply(portionUnits),
                entry.getBaseCarbohydrate().setScale(3).unscaledValue().multiply(portionUnits),
                entry.getBaseFat().setScale(3).unscaledValue().multiply(portionUnits), denominator);
    }

    IntakeNutrition add(IntakeNutrition other) {
        BigInteger common = denominator.divide(denominator.gcd(other.denominator)).multiply(other.denominator);
        BigInteger leftFactor = common.divide(denominator);
        BigInteger rightFactor = common.divide(other.denominator);
        return new IntakeNutrition(protein.multiply(leftFactor).add(other.protein.multiply(rightFactor)),
                carbohydrate.multiply(leftFactor).add(other.carbohydrate.multiply(rightFactor)),
                fat.multiply(leftFactor).add(other.fat.multiply(rightFactor)), common);
    }

    MacroDtos.Totals display() {
        return new MacroDtos.Totals(display(protein), display(carbohydrate), display(fat));
    }

    GoalDtos.Progress progress(NutrientGoal goal) {
        return new GoalDtos.Progress(goal == null ? null : goal.getEffectiveDate(),
                progress(protein, goal == null ? null : goal.getProtein()),
                progress(carbohydrate, goal == null ? null : goal.getCarbohydrate()),
                progress(fat, goal == null ? null : goal.getFat()));
    }

    private GoalDtos.NutrientProgress progress(BigInteger numerator, BigDecimal target) {
        String consumed = display(numerator);
        if (target == null) {
            return new GoalDtos.NutrientProgress(consumed, null, null, null, null, GoalDtos.Status.UNSET);
        }
        BigDecimal divisor = new BigDecimal(denominator);
        BigDecimal exactNumerator = new BigDecimal(numerator);
        BigDecimal targetNumerator = target.multiply(divisor);
        BigDecimal difference = targetNumerator.subtract(exactNumerator);
        GoalDtos.Status status = difference.signum() > 0 ? GoalDtos.Status.REMAINING
                : difference.signum() < 0 ? GoalDtos.Status.EXCEEDED : GoalDtos.Status.MET;
        String percentage = exactNumerator.multiply(BigDecimal.valueOf(100))
                .divide(targetNumerator, 1, RoundingMode.HALF_UP).toPlainString();
        String remaining = difference.max(BigDecimal.ZERO).divide(divisor, 1, RoundingMode.HALF_UP).toPlainString();
        String above = difference.negate().max(BigDecimal.ZERO).divide(divisor, 1, RoundingMode.HALF_UP).toPlainString();
        return new GoalDtos.NutrientProgress(consumed, target.stripTrailingZeros().toPlainString(), percentage, remaining, above, status);
    }

    private String display(BigInteger numerator) {
        return new BigDecimal(numerator).divide(new BigDecimal(denominator), 1, RoundingMode.HALF_UP).toPlainString();
    }
}
