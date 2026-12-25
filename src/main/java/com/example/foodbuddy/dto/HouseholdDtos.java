package com.example.foodbuddy.dto;

import com.example.foodbuddy.models.HouseholdRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class HouseholdDtos {
    private HouseholdDtos() {}

    public record Create(@NotBlank @Size(max = 100) String name,
                         @NotBlank @Size(max = 100) String timezone) {}

    public record Join(@NotBlank @Size(max = 36) String joinId) {}

    public record Timezone(@NotBlank @Size(max = 100) String timezone) {}

    public record Summary(Long id, String name, String timezone, HouseholdRole role) {}

    public record Member(Long profileId, String email, HouseholdRole role) {}

    public record Details(Long id, String name, String timezone, HouseholdRole role,
                          String joinId, List<Member> members) {}
}
