package com.example.foodbuddy.services;

import com.example.foodbuddy.dto.RecipeDtos;
import com.example.foodbuddy.models.Household;
import com.example.foodbuddy.models.Ingredient;
import com.example.foodbuddy.models.Recipe;
import com.example.foodbuddy.repositories.IngredientRepository;
import com.example.foodbuddy.repositories.RecipeRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class RecipeService {
    private final HouseholdService households;
    private final RecipeRepository recipes;
    private final IngredientRepository ingredients;

    public RecipeService(HouseholdService households, RecipeRepository recipes, IngredientRepository ingredients) {
        this.households = households;
        this.recipes = recipes;
        this.ingredients = ingredients;
    }

    @Transactional
    public RecipeDtos.Details create(String email, RecipeDtos.Create request) {
        Household household = households.lockCurrentMembership(email).getHousehold();
        int servings = servings(request.baseServings());
        List<IngredientAmount> lines = validateLines(household.getId(), request.ingredients());
        Recipe recipe = new Recipe(household, request.title().strip(), servings, instructions(request.instructions()));
        addLines(recipe, lines);
        return details(recipes.save(recipe));
    }

    @Transactional
    public RecipeDtos.Details update(String email, Long id, RecipeDtos.Update request) {
        Long householdId = households.lockCurrentMembership(email).getHousehold().getId();
        Recipe recipe = lockRecipe(id, householdId);
        requireEditable(recipe, request.expectedRevision());
        int servings = servings(request.baseServings());
        List<IngredientAmount> lines = validateLines(householdId, request.ingredients());
        // Remove previous lines before inserting replacements to respect the unique recipe/ingredient constraint.
        recipe.getLines().clear();
        recipes.flush();
        recipe.editDetails(request.title().strip(), servings, instructions(request.instructions()));
        addLines(recipe, lines);
        return details(recipe);
    }

    @Transactional
    public RecipeDtos.Details archive(String email, Long id, RecipeDtos.Archive request) {
        Long householdId = households.lockCurrentMembership(email).getHousehold().getId();
        Recipe recipe = lockRecipe(id, householdId);
        requireEditable(recipe, request.expectedRevision());
        recipe.archive();
        return details(recipe);
    }

    @Transactional(readOnly = true)
    public RecipeDtos.Catalog list(String email, boolean includeArchived, int page, int size) {
        Long householdId = households.currentMembership(email).getHousehold().getId();
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a valid page number and page size from 1 to 100.");
        }
        PageRequest pagination = PageRequest.of(page, size);
        Page<Recipe> result = includeArchived ? recipes.findAllByHousehold_IdOrderByTitleAscIdAsc(householdId, pagination)
                : recipes.findAllByHousehold_IdAndArchivedFalseOrderByTitleAscIdAsc(householdId, pagination);
        Page<RecipeDtos.Summary> summaries = result.map(recipe -> new RecipeDtos.Summary(recipe.getId(), recipe.getTitle(),
                recipe.getBaseServings(), recipe.getRevision(), recipe.isArchived()));
        return new RecipeDtos.Catalog(summaries.getContent(), summaries.getNumber(), summaries.getTotalPages(), summaries.getTotalElements());
    }

    @Transactional(readOnly = true)
    public RecipeDtos.Details get(String email, Long id) {
        Long householdId = households.currentMembership(email).getHousehold().getId();
        return recipes.findByIdAndHousehold_Id(id, householdId).map(this::details).orElseThrow(this::notFound);
    }

    private Recipe lockRecipe(Long id, Long householdId) {
        return recipes.lockByIdAndHouseholdId(id, householdId).orElseThrow(this::notFound);
    }

    private void requireEditable(Recipe recipe, Long expectedRevision) {
        if (recipe.getRevision() != expectedRevision) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Recipe changed. Reload the latest recipe before making changes.");
        }
        if (recipe.isArchived()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Archived recipes cannot be edited.");
        }
    }

    private int servings(BigDecimal number) {
        try {
            return number.intValueExact();
        } catch (ArithmeticException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Base servings must be a positive whole number.");
        }
    }

    private List<IngredientAmount> validateLines(Long householdId, List<RecipeDtos.Line> lines) {
        Set<Long> ids = new HashSet<>();
        for (RecipeDtos.Line line : lines) {
            if (!ids.add(line.ingredientId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Each ingredient may appear only once in a recipe.");
            }
        }
        Map<Long, Ingredient> catalog = ingredients.findAllByHousehold_IdAndIdIn(householdId, ids).stream()
                .collect(Collectors.toMap(Ingredient::getId, Function.identity()));
        if (catalog.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "One or more recipe ingredients were not found in your household.");
        }
        return lines.stream().map(line -> {
            Ingredient ingredient = catalog.get(line.ingredientId());
            if (ingredient.getUnit().isFractionalPiece(line.quantity())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a whole number of pieces for " + ingredient.getName() + ".");
            }
            return new IngredientAmount(ingredient, line.quantity());
        }).toList();
    }

    private void addLines(Recipe recipe, List<IngredientAmount> lines) {
        lines.forEach(line -> recipe.addIngredient(line.ingredient(), line.quantity()));
    }

    private String instructions(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private RecipeDtos.Details details(Recipe recipe) {
        List<RecipeDtos.LineDetails> lines = recipe.getLines().stream().map(line -> {
            Ingredient ingredient = line.getIngredient();
            return new RecipeDtos.LineDetails(ingredient.getId(), ingredient.getName(), ingredient.getUnit(),
                    line.getQuantity().stripTrailingZeros().toPlainString());
        }).toList();
        return new RecipeDtos.Details(recipe.getId(), recipe.getTitle(), recipe.getBaseServings(), recipe.getInstructions(),
                recipe.getRevision(), recipe.isArchived(), lines);
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe was not found.");
    }

    private record IngredientAmount(Ingredient ingredient, BigDecimal quantity) {}
}
