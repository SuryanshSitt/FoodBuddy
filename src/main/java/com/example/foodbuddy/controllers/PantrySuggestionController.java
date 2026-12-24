package com.example.foodbuddy.controllers;

import com.example.foodbuddy.dto.PantryRecipeDtos;
import com.example.foodbuddy.services.PantrySuggestionService;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;

@RestController
@RequestMapping("/api/recipes/suggestions")
public class PantrySuggestionController {
    private final PantrySuggestionService suggestions;

    public PantrySuggestionController(PantrySuggestionService suggestions) {
        this.suggestions = suggestions;
    }

    @PostMapping
    public PantryRecipeDtos.Result request(Principal principal, @RequestParam(defaultValue = "false") boolean retry) {
        return suggestions.request(principal.getName(), retry);
    }
}
