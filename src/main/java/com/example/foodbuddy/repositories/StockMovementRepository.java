package com.example.foodbuddy.repositories;

import com.example.foodbuddy.models.StockMovement;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {
    @EntityGraph(attributePaths = "actor")
    List<StockMovement> findAllByBatch_Id(Long batchId);
}
