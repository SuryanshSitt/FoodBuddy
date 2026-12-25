package com.example.foodbuddy.controllers;

import com.example.foodbuddy.dto.GoalDtos;
import com.example.foodbuddy.services.NutrientGoalService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;

@RestController
@RequestMapping("/api/profiles/me")
public class ProfileController {
    private final NutrientGoalService goals;

    public ProfileController(NutrientGoalService goals) {
        this.goals = goals;
    }

    @GetMapping
    public GoalDtos.Profile me(Principal principal, @Valid @ModelAttribute GoalDtos.ProfileRequest request) {
        return goals.get(principal.getName(), request);
    }

    @PutMapping("/nutrient-goals")
    public GoalDtos.Profile updateGoals(Principal principal, @Valid @RequestBody GoalDtos.Update request) {
        return goals.update(principal.getName(), request);
    }
}
