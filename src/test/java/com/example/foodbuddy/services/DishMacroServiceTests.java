package com.example.foodbuddy.services;

import com.example.foodbuddy.models.DishMacro;
import com.example.foodbuddy.models.Recipe;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;

class DishMacroServiceTests {
    @Test
    void roundsOnlyTheDisplayedTotalsAndPreservesExactBaseValues() {
        Recipe recipe = new Recipe(null, "Recipe", 2, null);
        DishMacro macro = new DishMacro(recipe, new BigDecimal("0.249"), new BigDecimal("9999999999999.999"), BigDecimal.ZERO, false);
        DishMacroService service = new DishMacroService(null, null, null);
        var profile = service.profile(recipe, macro, 3);
        assertThat(profile.base().protein()).isEqualTo("0.249");
        assertThat(profile.baseDisplay().protein()).isEqualTo("0.2");
        assertThat(profile.perServing().protein()).isEqualTo("0.1");
        assertThat(profile.selected().protein()).isEqualTo("0.4");
        assertThat(profile.baseDisplay().carbohydrate()).isEqualTo("10000000000000.0");
        assertThat(profile.selected().fat()).isEqualTo("0.0");
        assertThat(profile.complete()).isTrue();
        macro.requireReview();
        recipe.editDetails("Recipe", 3, null);
        var needsReview = service.profile(recipe, macro, 2);
        assertThat(needsReview.reviewedBaseServings()).isEqualTo(2);
        assertThat(needsReview.complete()).isFalse();
        assertThat(needsReview.perServing()).isNull();
        assertThat(needsReview.selected()).isNull();
        assertThat(needsReview.base().protein()).isEqualTo("0.249");
    }
}
