package com.example.foodbuddy.repositories;

import com.example.foodbuddy.models.Household;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface HouseholdRepository extends JpaRepository<Household, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Household h where h.joinId = :joinId")
    Optional<Household> lockByJoinId(@Param("joinId") String joinId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Household h where h.id = :id")
    Optional<Household> lockById(@Param("id") Long id);
}
