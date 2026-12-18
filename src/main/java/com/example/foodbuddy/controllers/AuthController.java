package com.example.foodbuddy.controllers;

import com.example.foodbuddy.dto.AuthDtos;
import com.example.foodbuddy.services.ProfileService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final ProfileService profiles;

    public AuthController(ProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping("/csrf")
    public AuthDtos.Csrf csrf(CsrfToken token) {
        return new AuthDtos.Csrf(token.getToken(), token.getHeaderName());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthDtos.Account register(@Valid @RequestBody AuthDtos.Registration request) {
        return profiles.register(request);
    }

    @GetMapping("/me")
    public AuthDtos.Account me(Principal principal) {
        return profiles.me(principal.getName());
    }
}
