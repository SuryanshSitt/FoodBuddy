package com.example.foodbuddy.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {
    private AuthDtos() {}

    public record Registration(@NotBlank @Email @Size(max = 254) String email,
                               @NotBlank @Size(min = 15, max = 128) String password) {}

    public record Account(Long id, String email, HouseholdDtos.Summary household) {}

    public record Csrf(String token, String headerName) {}
}
