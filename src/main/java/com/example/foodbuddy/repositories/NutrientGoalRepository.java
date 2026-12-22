package com.example.foodbuddy.repositories;

import com.example.foodbuddy.models.NutrientGoal;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface NutrientGoalRepository extends JpaRepository<NutrientGoal, Long> {
    Optional<NutrientGoal> findByProfile_IdAndEffectiveDate(Long profileId, LocalDate effectiveDate);
    Optional<NutrientGoal> findFirstByProfile_IdAndEffectiveDateLessThanEqualOrderByEffectiveDateDesc(Long profileId, LocalDate date);
    List<NutrientGoal> findAllByProfile_IdOrderByEffectiveDateDesc(Long profileId);
}
