package com.example.foodbuddy.repositories;

import com.example.foodbuddy.models.RecipeSuggestionRun;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecipeSuggestionRunRepository extends JpaRepository<RecipeSuggestionRun, Long> {
    boolean existsByHousehold_IdAndFingerprint(Long householdId, String fingerprint);
}
