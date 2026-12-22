package com.example.foodbuddy.services;

import com.example.foodbuddy.dto.IngredientDtos;
import com.example.foodbuddy.models.Household;
import com.example.foodbuddy.models.Ingredient;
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

    public IngredientService(IngredientRepository ingredients, HouseholdService households) {
        this.ingredients = ingredients;
        this.households = households;
    }

    @Transactional
    public IngredientDtos.Details create(String email, IngredientDtos.Create request) {
        Household household = households.lockCurrentMembership(email).getHousehold();
        String name = displayName(request.name());
        String normalizedName = name.toLowerCase(Locale.ROOT);
        if (normalizedName.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ingredient name is too long.");
        }
        if (ingredients.existsByHousehold_IdAndNormalizedName(household.getId(), normalizedName)) {
            throw duplicateName();
        }
        try {
            return details(ingredients.saveAndFlush(new Ingredient(household, name, normalizedName, request.unit())));
        } catch (DataIntegrityViolationException exception) {
            throw duplicateName();
        }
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
        return new IngredientDtos.Details(ingredient.getId(), ingredient.getName(), ingredient.getUnit());
    }

    private ResponseStatusException duplicateName() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "An ingredient with that name already exists in your household.");
    }
}
