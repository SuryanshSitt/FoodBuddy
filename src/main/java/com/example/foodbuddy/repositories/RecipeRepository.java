package com.example.foodbuddy.repositories;

import com.example.foodbuddy.models.Recipe;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;

public interface RecipeRepository extends JpaRepository<Recipe, Long> {
    Page<Recipe> findAllByHousehold_IdAndArchivedFalseOrderByTitleAscIdAsc(Long householdId, Pageable pageable);

    Page<Recipe> findAllByHousehold_IdOrderByTitleAscIdAsc(Long householdId, Pageable pageable);

    Optional<Recipe> findByIdAndHousehold_Id(Long id, Long householdId);

    @EntityGraph(attributePaths = {"lines", "lines.ingredient"})
    List<Recipe> findAllByHousehold_IdAndSuggestionFingerprintAndArchivedFalseOrderByCookingMinutesAscIdAsc(Long householdId, String fingerprint);

    @EntityGraph(attributePaths = {"lines", "lines.ingredient"})
    Optional<Recipe> findWithLinesByIdAndHousehold_Id(Long id, Long householdId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Recipe r where r.id = :id and r.household.id = :householdId")
    Optional<Recipe> lockByIdAndHouseholdId(@Param("id") Long id, @Param("householdId") Long householdId);
}
