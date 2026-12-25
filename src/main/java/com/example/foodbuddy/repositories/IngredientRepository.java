package com.example.foodbuddy.repositories;

import com.example.foodbuddy.models.Ingredient;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Collection;
import java.util.Optional;

public interface IngredientRepository extends JpaRepository<Ingredient, Long> {
    List<Ingredient> findAllByHousehold_IdOrderByNormalizedNameAsc(Long householdId);

    Page<Ingredient> findAllByHousehold_IdOrderByNormalizedNameAsc(Long householdId, Pageable pageable);

    Optional<Ingredient> findByIdAndHousehold_Id(Long id, Long householdId);

    List<Ingredient> findAllByHousehold_IdAndIdIn(Long householdId, Collection<Long> ids);

    boolean existsByHousehold_IdAndNormalizedName(Long householdId, String normalizedName);

    Optional<Ingredient> findByHousehold_IdAndNormalizedName(Long householdId, String normalizedName);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Ingredient i where i.id = :id and i.household.id = :householdId")
    Optional<Ingredient> lockByIdAndHouseholdId(@Param("id") Long id, @Param("householdId") Long householdId);
}
