package com.example.foodbuddy.services;

import com.example.foodbuddy.dto.MacroDtos;
import com.example.foodbuddy.models.DishMacro;
import com.example.foodbuddy.models.Recipe;
import com.example.foodbuddy.repositories.DishMacroRepository;
import com.example.foodbuddy.repositories.RecipeRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.function.Function;

@Service
public class DishMacroService {
    private final HouseholdService households;
    private final RecipeRepository recipes;
    private final DishMacroRepository macros;

    public DishMacroService(HouseholdService households, RecipeRepository recipes, DishMacroRepository macros) {
        this.households = households;
        this.recipes = recipes;
        this.macros = macros;
    }

    @Transactional(readOnly = true)
    public MacroDtos.Profile get(String email, Long recipeId, Integer people) {
        Long householdId = households.currentMembership(email).getHousehold().getId();
        // Fetch the recipe revision and nutrition values together for a consistent preview.
        var snapshot = macros.findSnapshot(recipeId, householdId).orElseThrow(this::notFound);
        return profile(snapshot.getRecipe(), snapshot.getMacro(), people);
    }

    @Transactional
    public MacroDtos.Profile update(String email, Long recipeId, MacroDtos.Update request, Integer people) {
        Long householdId = households.lockCurrentMembership(email).getHousehold().getId();
        Recipe recipe = recipes.lockByIdAndHouseholdId(recipeId, householdId).orElseThrow(this::notFound);
        if (recipe.isArchived() || recipe.getRevision() != request.expectedRevision().longValueExact()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Recipe changed or was archived. Reload it before editing nutrition.");
        }
        DishMacro macro = macros.findById(recipeId).orElse(null);
        if (macro == null) {
            macro = macros.save(new DishMacro(recipe, request.protein(), request.carbohydrate(), request.fat(), false));
        } else {
            macro.review(request.protein(), request.carbohydrate(), request.fat());
        }
        recipe.nutritionUpdated();
        return profile(recipe, macro, people);
    }

    MacroDtos.Profile profile(Recipe recipe, DishMacro macro, Integer requestedPeople) {
        int baseServings = recipe.getBaseServings();
        int people = requestedPeople == null ? baseServings : requestedPeople;
        boolean needsReview = macro != null && macro.isNeedsReview();
        MacroDtos.Totals base = totals(macro, value -> value.stripTrailingZeros().toPlainString());
        MacroDtos.Totals baseDisplay = totals(macro, value -> value.setScale(1, RoundingMode.HALF_UP).toPlainString());
        MacroDtos.Totals perServing = needsReview ? null : totals(macro, value -> scaled(value, 1, baseServings));
        MacroDtos.Totals selected = needsReview ? null : totals(macro, value -> scaled(value, people, baseServings));
        return new MacroDtos.Profile(recipe.getId(), recipe.getRevision(), baseServings, people,
                macro == null ? null : macro.getReviewedBaseServings(),
                macro != null && macro.isComplete(), needsReview, macro != null && macro.isEstimated(),
                base, baseDisplay, perServing, selected);
    }

    private MacroDtos.Totals totals(DishMacro macro, Function<BigDecimal, String> format) {
        if (macro == null) return new MacroDtos.Totals(null, null, null);
        return new MacroDtos.Totals(format(macro.getProtein(), format), format(macro.getCarbohydrate(), format),
                format(macro.getFat(), format));
    }

    private String format(BigDecimal value, Function<BigDecimal, String> format) {
        return value == null ? null : format.apply(value);
    }

    private String scaled(BigDecimal amount, int people, int baseServings) {
        return amount.multiply(BigDecimal.valueOf(people))
                .divide(BigDecimal.valueOf(baseServings), 1, RoundingMode.HALF_UP).toPlainString();
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe was not found.");
    }
}
