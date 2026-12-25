package com.example.foodbuddy.integrations.gemini;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;

class GeminiRecipeResponseAdapterTests {
    @Test
    void validatesPantryRecipeMetadataAndQuantities() {
        var mapper = JsonMapper.builder().build();
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var adapter = new GeminiRecipeResponseAdapter(mapper, factory.getValidator());
            String result = """
                    {"recipes":[{"title":"Rice bowl","baseServings":1,"instructions":"Cook rice.",
                    "cookingMinutes":20,"difficulty":"EASY","ingredients":[{"ingredientId":1,"quantity":200}],
                    "macros":{"protein":10,"carbohydrate":45,"fat":0}}]}
                    """;
            assertThat(adapter.adaptSuggestions(envelope(mapper, result))).singleElement()
                    .satisfies(draft -> assertThat(draft.cookingMinutes()).isEqualTo(20));
            assertThatThrownBy(() -> adapter.adaptSuggestions(envelope(mapper, result.replace("\"baseServings\":1", "\"baseServings\":3"))))
                    .isInstanceOf(ResponseStatusException.class);
            assertThatThrownBy(() -> adapter.adaptSuggestions(envelope(mapper, result.replace("EASY", "UNKNOWN"))))
                    .isInstanceOf(ResponseStatusException.class);
            assertThatThrownBy(() -> adapter.adaptSuggestions(envelope(mapper, result.replace("cookingMinutes\":20", "cookingMinutes\":-1"))))
                    .isInstanceOf(ResponseStatusException.class);
        }
    }
    @Test
    void validatesStructuredRecipeAndRejectsUnsafeOrInvalidOutput() {
        var mapper = JsonMapper.builder().build();
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var adapter = new GeminiRecipeResponseAdapter(mapper, factory.getValidator());
            String result = """
                    {"status":"RECIPE","recipe":{"title":"Omelette","baseServings":2,"instructions":"Cook eggs.",
                    "ingredients":[{"name":"Eggs","unit":"PIECE","quantity":2}],
                    "macros":{"protein":12.5,"carbohydrate":1,"fat":10}}}
                    """;
            assertThat(adapter.adapt(envelope(mapper, result), BigDecimal.valueOf(2)).macros().protein())
                    .isEqualByComparingTo("12.5");
            for (String invalid : List.of(result.replace("PIECE", "CUP"), result.replace("\"quantity\":2", "\"quantity\":1.5"),
                    result.replace("\"fat\":10", "\"fat\":-10"), result.replace("\"baseServings\":2", "\"baseServings\":3"), "not json")) {
                assertThatThrownBy(() -> adapter.adapt(envelope(mapper, invalid), BigDecimal.valueOf(2)))
                        .isInstanceOf(ResponseStatusException.class);
            }
            assertThatThrownBy(() -> adapter.adapt(envelope(mapper, "{\"status\":\"NOT_RECIPE\",\"recipe\":null}"), BigDecimal.valueOf(2)))
                    .isInstanceOf(ResponseStatusException.class);
        }
    }

    private String envelope(JsonMapper mapper, String result) {
        return mapper.writeValueAsString(Map.of("status", "completed", "steps", List.of(
                Map.of("type", "thought", "content", List.of()),
                Map.of("type", "model_output", "content", List.of(Map.of("type", "text", "text", result))))));
    }
}
