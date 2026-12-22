package com.example.foodbuddy.services;

import com.example.foodbuddy.dto.AvailabilityDtos;
import com.example.foodbuddy.dto.CookingDtos;
import com.example.foodbuddy.models.*;
import com.example.foodbuddy.repositories.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class CookingService {
    private final HouseholdService memberships;
    private final HouseholdRepository households;
    private final RecipeRepository recipes;
    private final IngredientRepository ingredients;
    private final StockBatchRepository batches;
    private final StockMovementRepository movements;
    private final CookingSessionRepository sessions;
    private final AvailabilityService availability;

    public CookingService(HouseholdService memberships, HouseholdRepository households, RecipeRepository recipes,
                          IngredientRepository ingredients, StockBatchRepository batches, StockMovementRepository movements,
                          CookingSessionRepository sessions, AvailabilityService availability) {
        this.memberships = memberships;
        this.households = households;
        this.recipes = recipes;
        this.ingredients = ingredients;
        this.batches = batches;
        this.movements = movements;
        this.sessions = sessions;
        this.availability = availability;
    }

    @Transactional
    public CookingDtos.Receipt cook(String email, Long recipeId, CookingDtos.Request request) {
        HouseholdMember member = memberships.lockCurrentMembership(email);
        // A household lock makes key reservation and lookup atomic even when the key has no row yet.
        Household household = households.lockById(member.getHousehold().getId()).orElseThrow();
        int people = request.people().intValueExact();
        long revision = request.expectedRevision().longValueExact();
        var previous = sessions.findByHousehold_IdAndRequestKey(household.getId(), request.requestKey());
        if (previous.isPresent()) {
            CookingSession session = previous.get();
            if (!session.matches(recipeId, revision, people)) {
                throw conflict("This cooking request key was already used for a different confirmation.");
            }
            return receipt(session);
        }

        Recipe recipe = recipes.lockByIdAndHouseholdId(recipeId, household.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe was not found."));
        if (recipe.getRevision() != revision || recipe.isArchived()) {
            throw conflict("Recipe changed or was archived. Reload it before confirming.");
        }
        Map<Long, Ingredient> lockedIngredients = new HashMap<>();
        List<Long> ids = recipe.getLines().stream().map(line -> line.getIngredient().getId()).sorted().toList();
        for (Long id : ids) {
            Ingredient ingredient = ingredients.lockByIdAndHouseholdId(id, household.getId())
                    .orElseThrow(() -> conflict("A recipe ingredient is no longer available."));
            lockedIngredients.put(id, ingredient);
        }
        LocalDate today = LocalDate.now(ZoneId.of(household.getTimezone()));
        AvailabilityDtos.Preview preview = availability.calculate(recipe, people, today);
        if (!preview.readyToCook()) {
            throw conflict(preview.suggestedPeople() != null
                    ? "The selected headcount requires fractional pieces. Choose a compatible headcount."
                    : "Stock changed or is insufficient. Review the latest availability.");
        }

        CookingSession session = new CookingSession(household, recipe, people, request.requestKey());
        for (AvailabilityDtos.IngredientRequirement line : preview.ingredients()) {
            BigDecimal required = new BigDecimal(line.requiredQuantity());
            session.addLine(lockedIngredients.get(line.ingredientId()), required,
                    new BigDecimal(line.usableQuantity()).subtract(required));
        }
        // Insert the unique request key before changing any balances; everything rolls back together.
        sessions.saveAndFlush(session);
        List<Long> batchIds = preview.ingredients().stream().flatMap(line -> line.deductions().stream())
                .map(AvailabilityDtos.Deduction::batchId).toList();
        Map<Long, StockBatch> allocatedBatches = batches.findAllById(batchIds).stream()
                .collect(Collectors.toMap(StockBatch::getId, Function.identity()));
        for (AvailabilityDtos.IngredientRequirement line : preview.ingredients()) {
            for (AvailabilityDtos.Deduction deduction : line.deductions()) {
                StockBatch batch = allocatedBatches.get(deduction.batchId());
                BigDecimal delta = batch.changeBalance(batch.getRemainingQty().subtract(new BigDecimal(deduction.quantity())));
                movements.save(StockMovement.cooking(batch, delta, session, member.getProfile()));
            }
        }
        return receipt(session);
    }

    private CookingDtos.Receipt receipt(CookingSession session) {
        Map<Long, List<StockMovement>> byIngredient = movements.findAllByCookingSession_IdOrderByIdAsc(session.getId()).stream()
                .collect(Collectors.groupingBy(movement -> movement.getBatch().getIngredient().getId()));
        List<CookingDtos.Line> lines = session.getLines().stream().map(line -> {
            List<CookingDtos.Batch> consumed = byIngredient.getOrDefault(line.getIngredient().getId(), List.of()).stream()
                    .map(movement -> new CookingDtos.Batch(movement.getBatch().getId(), movement.getExpiryAtCooking(),
                            number(movement.getDeltaQty().negate()), number(movement.getRemainingAfterCooking())))
                    .toList();
            return new CookingDtos.Line(line.getIngredient().getId(), line.getIngredientName(), line.getUnit(),
                    number(line.getRequiredQuantity()), number(line.getRemainingUsableQuantity()), consumed);
        }).toList();
        return new CookingDtos.Receipt(session.getId(), session.getRecipe().getId(), session.getRecipeRevision(),
                session.getTitle(), session.getPeople(), session.getCookedAt(), lines);
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private String number(BigDecimal quantity) {
        return quantity.stripTrailingZeros().toPlainString();
    }
}
