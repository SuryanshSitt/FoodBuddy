package com.example.foodbuddy.services;

import com.example.foodbuddy.dto.IngredientDtos;
import com.example.foodbuddy.models.Household;
import com.example.foodbuddy.models.Ingredient;
import com.example.foodbuddy.models.HouseholdMember;
import com.example.foodbuddy.models.QuantityUnit;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import com.example.foodbuddy.repositories.IngredientRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

@Service
public class IngredientService {
    private final IngredientRepository ingredients;
    private final HouseholdService households;
    private final StockService stock;

    public IngredientService(IngredientRepository ingredients, HouseholdService households, StockService stock) {
        this.ingredients = ingredients;
        this.households = households;
        this.stock = stock;
    }

    @Transactional
    public IngredientDtos.Details create(String email, IngredientDtos.Create request) {
        HouseholdMember member = households.lockCurrentMembership(email);
        Household household = member.getHousehold();
        BigDecimal quantity = QuantityUnit.normalize(request.initialQuantity() == null ? BigDecimal.ZERO : request.initialQuantity(),
                request.quantityUnit(), request.unit(), true);
        String name = displayName(request.name());
        String normalizedName = name.toLowerCase(Locale.ROOT);
        if (normalizedName.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ingredient name is too long.");
        }
        if (ingredients.existsByHousehold_IdAndNormalizedName(household.getId(), normalizedName)) {
            throw duplicateName();
        }
        Ingredient ingredient;
        try {
            String description = request.description() == null || request.description().isBlank()
                    ? null : displayName(request.description());
            ingredient = ingredients.saveAndFlush(new Ingredient(household, name, normalizedName, request.unit(), description));
        } catch (DataIntegrityViolationException exception) {
            throw duplicateName();
        }
        if (quantity.signum() > 0) {
            LocalDate received = request.receivedOn() == null ? LocalDate.now(ZoneId.of(household.getTimezone())) : request.receivedOn();
            stock.recordReceipt(member, ingredient, quantity, received, request.expiresOn());
        }
        return details(ingredient);
    }

    static String displayName(String name) {
        return name.strip().replaceAll("\\s+", " ");
    }

    @Transactional(readOnly = true)
    public List<IngredientDtos.Details> list(String email) {
        Long householdId = households.currentMembership(email).getHousehold().getId();
        return ingredients.findAllByHousehold_IdOrderByNormalizedNameAsc(householdId).stream()
                .map(this::details).toList();
    }

    @Transactional(readOnly = true)
    public IngredientDtos.Details get(String email, Long id) {
        Long householdId = households.currentMembership(email).getHousehold().getId();
        return ingredients.findByIdAndHousehold_Id(id, householdId)
                .map(this::details)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ingredient was not found."));
    }

    private IngredientDtos.Details details(Ingredient ingredient) {
        return new IngredientDtos.Details(ingredient.getId(), ingredient.getName(), ingredient.getUnit(), ingredient.getDescription());
    }

    private ResponseStatusException duplicateName() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "An ingredient with that name already exists in your household.");
    }
}
