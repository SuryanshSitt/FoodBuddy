package com.example.foodbuddy.repositories;

import com.example.foodbuddy.models.HouseholdMember;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HouseholdMemberRepository extends JpaRepository<HouseholdMember, Long> {
    Optional<HouseholdMember> findByProfile_Id(Long profileId);

    Optional<HouseholdMember> findByHousehold_IdAndProfile_Id(Long householdId, Long profileId);

    List<HouseholdMember> findAllByHousehold_IdOrderByIdAsc(Long householdId);
}
