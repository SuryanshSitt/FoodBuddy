package com.example.foodbuddy.repositories;

import com.example.foodbuddy.models.DishMacro;
import com.example.foodbuddy.models.Recipe;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface DishMacroRepository extends JpaRepository<DishMacro, Long> {
    @Query("""
            select r as recipe, m as macro from Recipe r
            left join DishMacro m on m.recipe = r
            where r.id = :recipeId and r.household.id = :householdId
            """)
    Optional<Snapshot> findSnapshot(@Param("recipeId") Long recipeId, @Param("householdId") Long householdId);

    interface Snapshot {
        Recipe getRecipe();
        DishMacro getMacro();
    }
}
