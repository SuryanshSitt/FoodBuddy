package com.example.foodbuddy.repositories;

import com.example.foodbuddy.models.StockBatch;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StockBatchRepository extends JpaRepository<StockBatch, Long> {
    @EntityGraph(attributePaths = "ingredient")
    Page<StockBatch> findAllByIngredient_Household_IdOrderByReceivedOnDescIdDesc(Long householdId, Pageable pageable);

    @EntityGraph(attributePaths = "ingredient")
    Optional<StockBatch> findByIdAndIngredient_Household_Id(Long id, Long householdId);

    @Query("select b.ingredient.id from StockBatch b where b.id = :id and b.ingredient.household.id = :householdId")
    Optional<Long> findIngredientIdByBatchAndHousehold(@Param("id") Long id, @Param("householdId") Long householdId);

    @Query("""
            select b.ingredient.id as ingredientId, sum(b.remainingQty) as totalQty,
                   sum(case when b.expiresOn is null or b.expiresOn >= :today then b.remainingQty else 0 end) as usableQty
            from StockBatch b
            where b.ingredient.id in :ingredientIds
            group by b.ingredient.id
            """)
    List<Totals> totalsForIngredients(@Param("ingredientIds") Collection<Long> ingredientIds, @Param("today") LocalDate today);

    @Query("""
            select b from StockBatch b
            where b.ingredient.id in :ingredientIds and b.remainingQty > 0
              and (b.expiresOn is null or b.expiresOn >= :today)
            order by b.ingredient.id, case when b.expiresOn is null then 1 else 0 end, b.expiresOn, b.id
            """)
    List<StockBatch> findUsableBatches(@Param("ingredientIds") Collection<Long> ingredientIds, @Param("today") LocalDate today);

    interface Totals {
        Long getIngredientId();
        BigDecimal getTotalQty();
        BigDecimal getUsableQty();
    }
}
