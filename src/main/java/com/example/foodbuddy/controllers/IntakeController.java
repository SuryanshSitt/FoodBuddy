package com.example.foodbuddy.controllers;

import com.example.foodbuddy.dto.IntakeDtos;
import com.example.foodbuddy.services.IntakeService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;

@RestController
@RequestMapping("/api/intake")
public class IntakeController {
    private final IntakeService intake;

    public IntakeController(IntakeService intake) {
        this.intake = intake;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IntakeDtos.Entry create(Principal principal, @Valid @RequestBody IntakeDtos.Create request) {
        return intake.create(principal.getName(), request);
    }

    @GetMapping
    public IntakeDtos.Day list(Principal principal, @Valid @ModelAttribute IntakeDtos.DayRequest request) {
        return intake.list(principal.getName(), request.date());
    }

    @PutMapping("/{id}")
    public IntakeDtos.Entry update(Principal principal, @PathVariable Long id, @Valid @RequestBody IntakeDtos.Update request) {
        return intake.update(principal.getName(), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Principal principal, @PathVariable Long id, @Valid @ModelAttribute IntakeDtos.Delete request) {
        intake.delete(principal.getName(), id, request.expectedRevision());
    }
}
