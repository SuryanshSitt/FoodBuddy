package com.example.foodbuddy.services;

import com.example.foodbuddy.dto.PantryRecipeDtos;
import com.example.foodbuddy.dto.RecipeDtos;
import com.example.foodbuddy.models.*;
import com.example.foodbuddy.repositories.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PantrySuggestionStore {
    private final HouseholdService memberships;
    private final HouseholdRepository households;
    private final IngredientRepository ingredients;
    private final StockBatchRepository batches;
    private final RecipeRepository recipes;
    private final DishMacroRepository macros;
    private final RecipeSuggestionRunRepository runs;
    private final ObjectMapper mapper;

    public PantrySuggestionStore(HouseholdService memberships, HouseholdRepository households,
                                 IngredientRepository ingredients, StockBatchRepository batches, RecipeRepository recipes,
                                 DishMacroRepository macros, RecipeSuggestionRunRepository runs, ObjectMapper mapper) {
        this.memberships = memberships;
        this.households = households;
        this.ingredients = ingredients;
        this.batches = batches;
        this.recipes = recipes;
        this.macros = macros;
        this.runs = runs;
        this.mapper = mapper;
    }

    public record Snapshot(Long householdId, String fingerprint, List<PantryRecipeDtos.PantryIngredient> pantry) {}

    @Transactional(readOnly = true)
    public Snapshot snapshot(String email) {
        return snapshot(memberships.currentMembership(email).getHousehold());
    }

    private Snapshot snapshot(Household household) {
        var catalog = ingredients.findAllByHousehold_IdOrderByNormalizedNameAsc(household.getId());
        var ids = catalog.stream().map(Ingredient::getId).toList();
        LocalDate today = LocalDate.now(ZoneId.of(household.getTimezone()));
        Map<Long, StockBatchRepository.Totals> totals = ids.isEmpty() ? Map.of() : batches.totalsForIngredients(ids, today).stream()
                .collect(Collectors.toMap(StockBatchRepository.Totals::getIngredientId, Function.identity()));
        List<PantryRecipeDtos.PantryIngredient> pantry = catalog.stream()
                .filter(ingredient -> totals.containsKey(ingredient.getId()) && totals.get(ingredient.getId()).getUsableQty().signum() > 0)
                .map(ingredient -> new PantryRecipeDtos.PantryIngredient(ingredient.getId(), ingredient.getName(), ingredient.getUnit(),
                        totals.get(ingredient.getId()).getUsableQty().stripTrailingZeros(), ingredient.getDescription())).toList();
        try {
            String fingerprint = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(mapper.writeValueAsBytes(pantry)));
            return new Snapshot(household.getId(), fingerprint, pantry);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Transactional(readOnly = true)
    public Optional<List<RecipeDtos.Summary>> cached(Snapshot snapshot) {
        if (!runs.existsByHousehold_IdAndFingerprint(snapshot.householdId(), snapshot.fingerprint())) return Optional.empty();
        Map<Long, PantryRecipeDtos.PantryIngredient> pantry = byId(snapshot);
        return Optional.of(recipes.findAllByHousehold_IdAndSuggestionFingerprintAndArchivedFalseOrderByCookingMinutesAscIdAsc(
                snapshot.householdId(), snapshot.fingerprint()).stream()
                .filter(recipe -> recipe.getLines().stream().allMatch(line -> {
                    var available = pantry.get(line.getIngredient().getId());
                    return available != null && line.getQuantity().compareTo(available.usableQuantity()) <= 0;
                })).map(recipe -> new RecipeDtos.Summary(recipe.getId(), recipe.getTitle(), recipe.getBaseServings(),
                        recipe.getRevision(), recipe.isArchived(), recipe.getCookingMinutes(), recipe.getDifficulty())).toList());
    }

    @Transactional
    public boolean save(String email, Snapshot original, List<PantryRecipeDtos.Draft> drafts) {
        HouseholdMember member = memberships.lockCurrentMembership(email);
        if (!member.getHousehold().getId().equals(original.householdId())) return false;
        Household household = households.lockById(original.householdId()).orElseThrow();
        Map<Long, Ingredient> locked = new HashMap<>();
        for (Long id : original.pantry().stream().map(PantryRecipeDtos.PantryIngredient::ingredientId).sorted().toList()) {
            ingredients.lockByIdAndHouseholdId(id, household.getId()).ifPresent(ingredient -> locked.put(id, ingredient));
        }
        Snapshot current = snapshot(household);
        if (!current.fingerprint().equals(original.fingerprint())) return false;
        if (runs.existsByHousehold_IdAndFingerprint(household.getId(), original.fingerprint())) return true;
        Map<Long, PantryRecipeDtos.PantryIngredient> pantry = byId(current);
        Set<String> titles = new HashSet<>();
        for (PantryRecipeDtos.Draft draft : drafts) {
            if (!fits(draft, pantry) || !titles.add(draft.title().strip().toLowerCase(Locale.ROOT))) continue;
            Recipe recipe = new Recipe(household, draft.title().strip(), draft.baseServings(), draft.instructions().strip());
            recipe.markSuggested(original.fingerprint(), draft.cookingMinutes(), draft.difficulty());
            for (RecipeDtos.Line line : draft.ingredients()) {
                recipe.addIngredient(locked.get(line.ingredientId()), line.quantity());
            }
            recipes.save(recipe);
            var totals = draft.macros();
            macros.save(new DishMacro(recipe, totals.protein(), totals.carbohydrate(), totals.fat(), true));
        }
        runs.save(new RecipeSuggestionRun(household, original.fingerprint()));
        return true;
    }

    private Map<Long, PantryRecipeDtos.PantryIngredient> byId(Snapshot snapshot) {
        return snapshot.pantry().stream().collect(Collectors.toMap(PantryRecipeDtos.PantryIngredient::ingredientId, Function.identity()));
    }

    private boolean fits(PantryRecipeDtos.Draft draft, Map<Long, PantryRecipeDtos.PantryIngredient> pantry) {
        Set<Long> ids = new HashSet<>();
        for (RecipeDtos.Line line : draft.ingredients()) {
            var available = pantry.get(line.ingredientId());
            if (available == null || !ids.add(line.ingredientId()) || available.unit().isFractionalPiece(line.quantity())
                    || line.quantity().compareTo(available.usableQuantity()) > 0) return false;
        }
        return true;
    }
}
