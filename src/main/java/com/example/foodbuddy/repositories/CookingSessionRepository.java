package com.example.foodbuddy.repositories;

import com.example.foodbuddy.models.CookingSession;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface CookingSessionRepository extends JpaRepository<CookingSession, Long> {
    Optional<CookingSession> findByHousehold_IdAndRequestKey(Long householdId, String requestKey);
}
