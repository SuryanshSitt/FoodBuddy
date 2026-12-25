package com.example.foodbuddy.services;

import com.example.foodbuddy.models.Ingredient;
import com.example.foodbuddy.models.IngredientUnit;
import com.example.foodbuddy.models.Recipe;
import com.example.foodbuddy.repositories.StockBatchRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AvailabilityServiceTests {
    @Test
    void suggestsAHeadcountCompatibleWithEveryPieceIngredientAndRoundsVolumeUp() {
        Recipe recipe = new Recipe(null, "Meal", 6, null);
        recipe.addIngredient(ingredient(1L, "Eggs", IngredientUnit.PIECE), BigDecimal.valueOf(2));
        recipe.addIngredient(ingredient(2L, "Apples", IngredientUnit.PIECE), BigDecimal.valueOf(3));
        recipe.addIngredient(ingredient(3L, "Oil", IngredientUnit.MILLILITRE), new BigDecimal("0.001"));
        LocalDate today = LocalDate.of(2026, 12, 22);
        StockBatchRepository batches = mock(StockBatchRepository.class);
        when(batches.findUsableBatches(List.of(1L, 2L, 3L), today)).thenReturn(List.of());
        AvailabilityService service = new AvailabilityService(null, null, batches);

        var preview = service.calculate(recipe, 1, today);
        assertThat(preview.readyToCook()).isFalse();
        assertThat(preview.suggestedPeople()).isEqualTo(6);
        assertThat(preview.ingredients().get(0).requiredQuantity()).isEqualTo("1/3");
        assertThat(preview.ingredients().get(0).missingQuantity()).isEqualTo("1/3");
        assertThat(preview.ingredients().get(1).requiredQuantity()).isEqualTo("0.5");
        assertThat(preview.ingredients().get(2).requiredQuantity()).isEqualTo("0.001");
        assertThat(preview.ingredients().get(2).missingQuantity()).isEqualTo("0.001");

        var compatible = service.calculate(recipe, 6, today);
        assertThat(compatible.suggestedPeople()).isNull();
        assertThat(compatible.ingredients()).allMatch(line -> line.compatible());
        assertThat(compatible.readyToCook()).isFalse();
    }

    private Ingredient ingredient(Long id, String name, IngredientUnit unit) {
        Ingredient ingredient = new Ingredient(null, name, name.toLowerCase(java.util.Locale.ROOT), unit);
        ReflectionTestUtils.setField(ingredient, "id", id);
        return ingredient;
    }
}
