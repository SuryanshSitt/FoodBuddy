package com.example.foodbuddy.repositories;

import com.example.foodbuddy.models.Ingredient;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface IngredientRepository extends JpaRepository<Ingredient, Long> {
    List<Ingredient> findAllByHousehold_IdOrderByNormalizedNameAsc(Long householdId);

    Optional<Ingredient> findByIdAndHousehold_Id(Long id, Long householdId);

    boolean existsByHousehold_IdAndNormalizedName(Long householdId, String normalizedName);
}
