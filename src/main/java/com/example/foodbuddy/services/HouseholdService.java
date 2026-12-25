package com.example.foodbuddy.services;

import com.example.foodbuddy.dto.HouseholdDtos;
import com.example.foodbuddy.models.Household;
import com.example.foodbuddy.models.HouseholdMember;
import com.example.foodbuddy.models.HouseholdRole;
import com.example.foodbuddy.models.Profile;
import com.example.foodbuddy.repositories.HouseholdMemberRepository;
import com.example.foodbuddy.repositories.HouseholdRepository;
import com.example.foodbuddy.repositories.ProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

@Service
public class HouseholdService {
    private final ProfileRepository profiles;
    private final HouseholdRepository households;
    private final HouseholdMemberRepository members;

    public HouseholdService(ProfileRepository profiles, HouseholdRepository households,
                            HouseholdMemberRepository members) {
        this.profiles = profiles;
        this.households = households;
        this.members = members;
    }

    @Transactional
    public HouseholdDtos.Details create(String email, HouseholdDtos.Create request) {
        Profile profile = lockProfile(email);
        requireNoHousehold(profile);
        Household household = households.save(new Household(request.name().strip(), timezone(request.timezone())));
        HouseholdMember member = members.save(new HouseholdMember(profile, household, HouseholdRole.OWNER));
        return details(member);
    }

    @Transactional
    public HouseholdDtos.Details join(String email, HouseholdDtos.Join request) {
        Profile profile = lockProfile(email);
        requireNoHousehold(profile);
        String joinId = request.joinId().strip().toLowerCase(Locale.ROOT);
        Household household = households.lockByJoinId(joinId)
                .filter(found -> found.getJoinId().equals(joinId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Household join ID was not found."));
        HouseholdMember member = members.save(new HouseholdMember(profile, household, HouseholdRole.MEMBER));
        return details(member);
    }

    @Transactional(readOnly = true)
    public HouseholdDtos.Details get(String email, Long householdId) {
        Profile profile = profiles.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in again."));
        return details(requireMembership(profile, householdId));
    }

    @Transactional
    public HouseholdDtos.Details regenerateJoinId(String email, Long householdId) {
        HouseholdMember member = requireOwner(lockProfile(email), householdId);
        Household household = households.lockById(householdId).orElseThrow();
        household.regenerateJoinId();
        return details(member);
    }

    @Transactional
    public HouseholdDtos.Details changeTimezone(String email, Long householdId, HouseholdDtos.Timezone request) {
        HouseholdMember member = requireOwner(lockProfile(email), householdId);
        Household household = households.lockById(householdId).orElseThrow();
        household.changeTimezone(timezone(request.timezone()));
        return details(member);
    }

    @Transactional
    public void leave(String email, Long householdId) {
        HouseholdMember member = requireMembership(lockProfile(email), householdId);
        if (member.getRole() == HouseholdRole.OWNER) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Household owners cannot leave their household yet.");
        }
        members.delete(member);
    }

    @Transactional
    public void remove(String email, Long householdId, Long profileId) {
        requireOwner(lockProfile(email), householdId);
        HouseholdMember target = members.findByHousehold_IdAndProfile_Id(householdId, profileId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Household member was not found."));
        if (target.getRole() == HouseholdRole.OWNER) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The household owner cannot be removed.");
        }
        profiles.lockById(profileId).orElseThrow();
        // The member may have left while the profile lock was being acquired.
        members.findByHousehold_IdAndProfile_Id(householdId, profileId).ifPresent(members::delete);
    }

    private Profile lockProfile(String email) {
        return profiles.lockByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in again."));
    }

    HouseholdMember currentMembership(String email) {
        Profile profile = profiles.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in again."));
        return requireCurrentMembership(profile);
    }

    HouseholdMember lockCurrentMembership(String email) {
        return requireCurrentMembership(lockProfile(email));
    }

    private HouseholdMember requireCurrentMembership(Profile profile) {
        return members.findByProfile_Id(profile.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Join or create a household first."));
    }

    private void requireNoHousehold(Profile profile) {
        if (members.findByProfile_Id(profile.getId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already belong to a household.");
        }
    }

    private HouseholdMember requireMembership(Profile profile, Long householdId) {
        return members.findByHousehold_IdAndProfile_Id(householdId, profile.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this household."));
    }

    private HouseholdMember requireOwner(Profile profile, Long householdId) {
        HouseholdMember member = requireMembership(profile, householdId);
        if (member.getRole() != HouseholdRole.OWNER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the household owner can do this.");
        }
        return member;
    }

    private String timezone(String submitted) {
        try {
            return ZoneId.of(submitted.strip()).getId();
        } catch (DateTimeException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid timezone, such as Asia/Kolkata.");
        }
    }

    private HouseholdDtos.Details details(HouseholdMember viewer) {
        Household household = viewer.getHousehold();
        List<HouseholdDtos.Member> memberList = members.findAllByHousehold_IdOrderByIdAsc(household.getId()).stream()
                .map(member -> new HouseholdDtos.Member(member.getProfile().getId(), member.getProfile().getEmail(), member.getRole()))
                .toList();
        String joinId = viewer.getRole() == HouseholdRole.OWNER ? household.getJoinId() : null;
        return new HouseholdDtos.Details(household.getId(), household.getName(), household.getTimezone(),
                viewer.getRole(), joinId, memberList);
    }
}
