package com.example.foodbuddy.services;

import com.example.foodbuddy.dto.AvailabilityDtos;
import com.example.foodbuddy.models.Household;
import com.example.foodbuddy.models.Ingredient;
import com.example.foodbuddy.models.IngredientUnit;
import com.example.foodbuddy.models.Recipe;
import com.example.foodbuddy.models.RecipeIngredient;
import com.example.foodbuddy.models.StockBatch;
import com.example.foodbuddy.repositories.RecipeRepository;
import com.example.foodbuddy.repositories.StockBatchRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AvailabilityService {
    private final HouseholdService households;
    private final RecipeRepository recipes;
    private final StockBatchRepository batches;

    public AvailabilityService(HouseholdService households, RecipeRepository recipes, StockBatchRepository batches) {
        this.households = households;
        this.recipes = recipes;
        this.batches = batches;
    }

    @Transactional(readOnly = true)
    public AvailabilityDtos.Preview preview(String email, Long recipeId, int people) {
        Household household = households.currentMembership(email).getHousehold();
        Recipe recipe = recipes.findWithLinesByIdAndHousehold_Id(recipeId, household.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe was not found."));
        if (recipe.isArchived()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Archived recipes cannot be used for cooking.");
        }
        return calculate(recipe, people, LocalDate.now(ZoneId.of(household.getTimezone())));
    }

    AvailabilityDtos.Preview calculate(Recipe recipe, int people, LocalDate today) {
        List<Long> ingredientIds = recipe.getLines().stream().map(line -> line.getIngredient().getId()).toList();
        Map<Long, List<StockBatch>> stock = batches.findUsableBatches(ingredientIds, today).stream()
                .collect(Collectors.groupingBy(batch -> batch.getIngredient().getId()));
        BigDecimal servings = BigDecimal.valueOf(recipe.getBaseServings());
        List<AvailabilityDtos.IngredientRequirement> requirements = new ArrayList<>();
        boolean ready = true;
        BigInteger compatibleMultiple = BigInteger.ONE;

        for (RecipeIngredient line : recipe.getLines()) {
            Ingredient ingredient = line.getIngredient();
            BigDecimal numerator = line.getQuantity().multiply(BigDecimal.valueOf(people));
            List<StockBatch> eligible = stock.getOrDefault(ingredient.getId(), List.of());
            BigDecimal usable = eligible.stream().map(StockBatch::getRemainingQty).reduce(BigDecimal.ZERO, BigDecimal::add);
            boolean piece = ingredient.getUnit() == IngredientUnit.PIECE;
            boolean compatible = !piece || numerator.remainder(servings).signum() == 0;
            if (piece) {
                BigInteger base = servings.toBigIntegerExact();
                BigInteger multiple = base.divide(base.gcd(line.getQuantity().toBigIntegerExact()));
                compatibleMultiple = compatibleMultiple.divide(compatibleMultiple.gcd(multiple)).multiply(multiple);
            }

            String required;
            String missing;
            List<AvailabilityDtos.Deduction> deductions = List.of();
            if (compatible) {
                BigDecimal scaled = numerator.divide(servings, piece ? 0 : 3, RoundingMode.CEILING);
                BigDecimal shortage = scaled.subtract(usable).max(BigDecimal.ZERO);
                required = number(scaled);
                missing = number(shortage);
                deductions = allocate(eligible, scaled);
                ready &= shortage.signum() == 0;
            } else {
                required = fraction(numerator, servings);
                missing = fraction(numerator.subtract(usable.multiply(servings)).max(BigDecimal.ZERO), servings);
                ready = false;
            }
            requirements.add(new AvailabilityDtos.IngredientRequirement(ingredient.getId(), ingredient.getName(),
                    ingredient.getUnit(), number(line.getQuantity()), required, number(usable), missing, compatible, deductions));
        }
        Integer suggestion = requirements.stream().anyMatch(line -> !line.compatible()) ? compatibleMultiple.intValueExact() : null;
        return new AvailabilityDtos.Preview(recipe.getId(), recipe.getRevision(), recipe.getBaseServings(), people,
                today, ready, suggestion, requirements);
    }

    private List<AvailabilityDtos.Deduction> allocate(List<StockBatch> eligible, BigDecimal required) {
        List<AvailabilityDtos.Deduction> deductions = new ArrayList<>();
        BigDecimal outstanding = required;
        for (StockBatch batch : eligible) {
            if (outstanding.signum() == 0) break;
            BigDecimal quantity = outstanding.min(batch.getRemainingQty());
            deductions.add(new AvailabilityDtos.Deduction(batch.getId(), batch.getExpiresOn(), number(quantity)));
            outstanding = outstanding.subtract(quantity);
        }
        return deductions;
    }

    private String fraction(BigDecimal numerator, BigDecimal denominator) {
        try {
            return number(numerator.divide(denominator));
        } catch (ArithmeticException exception) {
            BigInteger top = numerator.toBigIntegerExact();
            BigInteger bottom = denominator.toBigIntegerExact();
            BigInteger divisor = top.gcd(bottom);
            return top.divide(divisor) + "/" + bottom.divide(divisor);
        }
    }

    private String number(BigDecimal quantity) {
        return quantity.stripTrailingZeros().toPlainString();
    }
}
