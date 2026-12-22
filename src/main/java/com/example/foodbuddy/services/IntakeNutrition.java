package com.example.foodbuddy.services;

import com.example.foodbuddy.dto.MacroDtos;
import com.example.foodbuddy.models.IntakeEntry;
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

    private String display(BigInteger numerator) {
        return new BigDecimal(numerator).divide(new BigDecimal(denominator), 1, RoundingMode.HALF_UP).toPlainString();
    }
}
