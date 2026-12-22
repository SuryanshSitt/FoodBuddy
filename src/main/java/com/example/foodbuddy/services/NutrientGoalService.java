package com.example.foodbuddy.services;

import com.example.foodbuddy.dto.GoalDtos;
import com.example.foodbuddy.dto.MacroDtos;
import com.example.foodbuddy.models.NutrientGoal;
import com.example.foodbuddy.models.Profile;
import com.example.foodbuddy.repositories.HouseholdMemberRepository;
import com.example.foodbuddy.repositories.NutrientGoalRepository;
import com.example.foodbuddy.repositories.ProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
public class NutrientGoalService {
    private final ProfileRepository profiles;
    private final HouseholdMemberRepository members;
    private final NutrientGoalRepository goals;

    public NutrientGoalService(ProfileRepository profiles, HouseholdMemberRepository members, NutrientGoalRepository goals) {
        this.profiles = profiles;
        this.members = members;
        this.goals = goals;
    }

    @Transactional(readOnly = true)
    public GoalDtos.Profile get(String email, GoalDtos.ProfileRequest request) {
        Profile profile = profiles.findByEmail(email).orElseThrow(this::unauthorized);
        LocalDate today = today(profile, request.timezone() == null ? "UTC" : request.timezone());
        return details(profile, today, request.date() == null ? today : request.date());
    }

    @Transactional
    public GoalDtos.Profile update(String email, GoalDtos.Update request) {
        // The profile lock serializes same-date updates and prevents duplicate effective dates.
        Profile profile = profiles.lockByEmail(email).orElseThrow(this::unauthorized);
        LocalDate today = today(profile, request.timezone());
        if (request.effectiveDate().isBefore(today)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Goals must start today or a future date.");
        }
        NutrientGoal goal = goals.findByProfile_IdAndEffectiveDate(profile.getId(), request.effectiveDate()).orElse(null);
        if (goal == null) {
            goals.save(new NutrientGoal(profile, request.effectiveDate(), request.protein(), request.carbohydrate(), request.fat()));
        } else {
            goal.update(request.protein(), request.carbohydrate(), request.fat());
        }
        return details(profile, today, today);
    }

    GoalDtos.Progress progress(Long profileId, LocalDate date, IntakeNutrition consumed) {
        NutrientGoal goal = goals.findFirstByProfile_IdAndEffectiveDateLessThanEqualOrderByEffectiveDateDesc(profileId, date)
                .orElse(null);
        return consumed.progress(goal);
    }

    private GoalDtos.Profile details(Profile profile, LocalDate today, LocalDate date) {
        List<GoalDtos.GoalSet> history = goals.findAllByProfile_IdOrderByEffectiveDateDesc(profile.getId()).stream()
                .map(goal -> new GoalDtos.GoalSet(goal.getEffectiveDate(), new MacroDtos.Totals(
                        number(goal.getProtein()), number(goal.getCarbohydrate()), number(goal.getFat())))).toList();
        GoalDtos.GoalSet applicable = history.stream().filter(goal -> !goal.effectiveDate().isAfter(date)).findFirst().orElse(null);
        return new GoalDtos.Profile(profile.getId(), profile.getEmail(), today, date, applicable, history);
    }

    private LocalDate today(Profile profile, String browserTimezone) {
        String timezone = members.findByProfile_Id(profile.getId()).map(member -> member.getHousehold().getTimezone())
                .orElse(browserTimezone);
        try {
            if (timezone == null || timezone.isBlank()) throw new DateTimeException("Missing timezone");
            return LocalDate.now(ZoneId.of(timezone));
        } catch (DateTimeException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid local timezone.");
        }
    }

    private String number(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }

    private ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in again.");
    }
}
