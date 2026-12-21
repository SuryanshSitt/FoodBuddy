package com.example.foodbuddy.controllers;

import com.example.foodbuddy.dto.IngredientDtos;
import com.example.foodbuddy.services.IngredientService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/ingredients")
public class IngredientController {
    private final IngredientService ingredients;

    public IngredientController(IngredientService ingredients) {
        this.ingredients = ingredients;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IngredientDtos.Details create(Principal principal, @Valid @RequestBody IngredientDtos.Create request) {
        return ingredients.create(principal.getName(), request);
    }

    @GetMapping
    public List<IngredientDtos.Details> list(Principal principal) {
        return ingredients.list(principal.getName());
    }

    @GetMapping("/{id}")
    public IngredientDtos.Details get(Principal principal, @PathVariable Long id) {
        return ingredients.get(principal.getName(), id);
    }
}
