package com.example.foodbuddy.repositories;

import com.example.foodbuddy.models.IntakeEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface IntakeEntryRepository extends JpaRepository<IntakeEntry, Long> {
    List<IntakeEntry> findAllByProfile_IdAndConsumptionDateOrderByIdDesc(Long profileId, LocalDate date);
    Optional<IntakeEntry> findByIdAndProfile_Id(Long id, Long profileId);
}
