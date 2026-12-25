package com.example.foodbuddy.controllers;

import com.example.foodbuddy.dto.RecipeDtos;
import com.example.foodbuddy.dto.GeneratedRecipeDtos;
import com.example.foodbuddy.dto.AvailabilityDtos;
import com.example.foodbuddy.dto.CookingDtos;
import com.example.foodbuddy.integrations.gemini.GeminiRecipeClient;
import com.example.foodbuddy.services.RecipeService;
import com.example.foodbuddy.services.AvailabilityService;
import com.example.foodbuddy.services.CookingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/recipes")
public class RecipeController {
    private final RecipeService recipes;
    private final GeminiRecipeClient gemini;
    private final AvailabilityService availability;
    private final CookingService cooking;

    public RecipeController(RecipeService recipes, GeminiRecipeClient gemini, AvailabilityService availability, CookingService cooking) {
        this.recipes = recipes;
        this.gemini = gemini;
        this.availability = availability;
        this.cooking = cooking;
    }

    @PostMapping("/{id}/cook")
    public CookingDtos.Receipt cook(Principal principal, @PathVariable Long id, @Valid @RequestBody CookingDtos.Request request) {
        return cooking.cook(principal.getName(), id, request);
    }

    @GetMapping("/{id}/availability")
    public AvailabilityDtos.Preview availability(Principal principal, @PathVariable Long id,
                                                  @Valid @ModelAttribute AvailabilityDtos.Request request) {
        return availability.preview(principal.getName(), id, request.people());
    }

    @PostMapping("/generate")
    public GeneratedRecipeDtos.Draft generate(Principal principal, @Valid @RequestBody GeneratedRecipeDtos.Request request) {
        recipes.requireMembership(principal.getName());
        return gemini.generate(request);
    }

    @PostMapping("/generated")
    @ResponseStatus(HttpStatus.CREATED)
    public RecipeDtos.Details saveGenerated(Principal principal, @Valid @RequestBody GeneratedRecipeDtos.Draft request) {
        return recipes.saveGenerated(principal.getName(), request);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RecipeDtos.Details create(Principal principal, @Valid @RequestBody RecipeDtos.Create request) {
        return recipes.create(principal.getName(), request);
    }

    @GetMapping
    public RecipeDtos.Catalog list(Principal principal, @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return recipes.list(principal.getName(), includeArchived, page, size);
    }

    @GetMapping("/{id}")
    public RecipeDtos.Details get(Principal principal, @PathVariable Long id) {
        return recipes.get(principal.getName(), id);
    }

    @PutMapping("/{id}")
    public RecipeDtos.Details update(Principal principal, @PathVariable Long id, @Valid @RequestBody RecipeDtos.Update request) {
        return recipes.update(principal.getName(), id, request);
    }

    @PostMapping("/{id}/archive")
    public RecipeDtos.Details archive(Principal principal, @PathVariable Long id, @Valid @RequestBody RecipeDtos.Archive request) {
        return recipes.archive(principal.getName(), id, request);
    }
}
