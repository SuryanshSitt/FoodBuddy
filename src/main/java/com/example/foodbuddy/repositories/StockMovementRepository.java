package com.example.foodbuddy.repositories;

import com.example.foodbuddy.models.StockMovement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {
    @EntityGraph(attributePaths = "actor")
    List<StockMovement> findAllByBatch_Id(Long batchId);

    @EntityGraph(attributePaths = {"batch", "batch.ingredient"})
    List<StockMovement> findAllByCookingSession_IdOrderByIdAsc(Long sessionId);

    @EntityGraph(attributePaths = {"actor", "batch", "batch.ingredient"})
    Page<StockMovement> findAllByBatch_Ingredient_Household_IdOrderByCreatedAtDescIdDesc(Long householdId, Pageable pageable);
}
