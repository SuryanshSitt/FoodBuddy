package com.example.foodbuddy.controllers;

import com.example.foodbuddy.dto.MacroDtos;
import com.example.foodbuddy.services.DishMacroService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;

@RestController
@RequestMapping("/api/recipes/{recipeId}/macros")
public class DishMacroController {
    private final DishMacroService macros;

    public DishMacroController(DishMacroService macros) {
        this.macros = macros;
    }

    @GetMapping
    public MacroDtos.Profile get(Principal principal, @PathVariable Long recipeId,
                                 @Valid @ModelAttribute MacroDtos.Selection selection) {
        return macros.get(principal.getName(), recipeId, selection.people());
    }

    @PutMapping
    public MacroDtos.Profile update(Principal principal, @PathVariable Long recipeId,
                                    @Valid @RequestBody MacroDtos.Update request,
                                    @Valid @ModelAttribute MacroDtos.Selection selection) {
        return macros.update(principal.getName(), recipeId, request, selection.people());
    }
}
