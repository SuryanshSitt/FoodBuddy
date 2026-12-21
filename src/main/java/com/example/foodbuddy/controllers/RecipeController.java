package com.example.foodbuddy.controllers;

import com.example.foodbuddy.dto.RecipeDtos;
import com.example.foodbuddy.services.RecipeService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/recipes")
public class RecipeController {
    private final RecipeService recipes;

    public RecipeController(RecipeService recipes) {
        this.recipes = recipes;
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
