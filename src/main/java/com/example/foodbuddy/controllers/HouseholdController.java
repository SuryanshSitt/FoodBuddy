package com.example.foodbuddy.controllers;

import com.example.foodbuddy.dto.HouseholdDtos;
import com.example.foodbuddy.services.HouseholdService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/households")
public class HouseholdController {
    private final HouseholdService households;

    public HouseholdController(HouseholdService households) {
        this.households = households;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public HouseholdDtos.Details create(Principal principal, @Valid @RequestBody HouseholdDtos.Create request) {
        return households.create(principal.getName(), request);
    }

    @PostMapping("/join")
    public HouseholdDtos.Details join(Principal principal, @Valid @RequestBody HouseholdDtos.Join request) {
        return households.join(principal.getName(), request);
    }

    @GetMapping("/{id}")
    public HouseholdDtos.Details get(Principal principal, @PathVariable Long id) {
        return households.get(principal.getName(), id);
    }

    @PostMapping("/{id}/regenerate-join-id")
    public HouseholdDtos.Details regenerateJoinId(Principal principal, @PathVariable Long id) {
        return households.regenerateJoinId(principal.getName(), id);
    }

    @PatchMapping("/{id}/timezone")
    public HouseholdDtos.Details timezone(Principal principal, @PathVariable Long id,
                                          @Valid @RequestBody HouseholdDtos.Timezone request) {
        return households.changeTimezone(principal.getName(), id, request);
    }

    @DeleteMapping("/{id}/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(Principal principal, @PathVariable Long id) {
        households.leave(principal.getName(), id);
    }

    @DeleteMapping("/{id}/members/{profileId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(Principal principal, @PathVariable Long id, @PathVariable Long profileId) {
        households.remove(principal.getName(), id, profileId);
    }
}
