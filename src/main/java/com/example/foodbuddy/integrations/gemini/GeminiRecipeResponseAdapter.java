package com.example.foodbuddy.integrations.gemini;

import com.example.foodbuddy.dto.GeneratedRecipeDtos;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Locale;

@Component
public class GeminiRecipeResponseAdapter {
    private final ObjectMapper mapper;
    private final Validator validator;

    public GeminiRecipeResponseAdapter(ObjectMapper mapper, Validator validator) {
        this.mapper = mapper;
        this.validator = validator;
    }

    public GeneratedRecipeDtos.Draft adapt(String response, BigDecimal servings) {
        try {
            JsonNode envelope = mapper.readTree(response);
            if (!"completed".equals(envelope.path("status").asText())) throw invalid();
            StringBuilder output = new StringBuilder();
            for (JsonNode step : envelope.path("steps")) {
                if ("model_output".equals(step.path("type").asText())) {
                    for (JsonNode part : step.path("content")) {
                        if ("text".equals(part.path("type").asText()) && part.path("text").isTextual()) {
                            output.append(part.path("text").asText());
                        }
                    }
                }
            }
            if (output.isEmpty() || output.length() > 64000) throw invalid();
            JsonNode result = mapper.readTree(output.toString());
            if ("NOT_RECIPE".equals(result.path("status").asText())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the name of a dish to generate a recipe.");
            }
            if (!"RECIPE".equals(result.path("status").asText())) throw invalid();
            JsonNode recipe = result.path("recipe");
            if (!recipe.path("baseServings").isNumber() || !recipe.path("title").isTextual()
                    || !recipe.path("instructions").isTextual() || !recipe.path("ingredients").isArray()) throw invalid();
            for (JsonNode line : recipe.path("ingredients")) {
                if (!line.path("name").isTextual() || !line.path("unit").isTextual() || !line.path("quantity").isNumber()) throw invalid();
            }
            JsonNode macros = recipe.path("macros");
            if (!macros.path("protein").isNumber() || !macros.path("carbohydrate").isNumber() || !macros.path("fat").isNumber()) throw invalid();
            GeneratedRecipeDtos.Draft draft = mapper.treeToValue(recipe, GeneratedRecipeDtos.Draft.class);
            if (!validator.validate(draft).isEmpty() || draft.baseServings().compareTo(servings) != 0) throw invalid();
            HashSet<String> names = new HashSet<>();
            for (GeneratedRecipeDtos.Line line : draft.ingredients()) {
                String normalized = line.name().strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
                if (normalized.length() > 100 || !names.add(normalized) || line.unit().isFractionalPiece(line.quantity())) throw invalid();
            }
            return draft;
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw invalid();
        }
    }

    private ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Gemini returned an invalid recipe. Please try again.");
    }
}
